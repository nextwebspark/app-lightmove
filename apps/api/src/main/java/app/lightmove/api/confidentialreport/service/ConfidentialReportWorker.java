package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.billing.usage.constant.UsageKind;
import app.lightmove.api.billing.usage.model.MeteredUse;
import app.lightmove.api.billing.usage.service.UsageRecorder;
import app.lightmove.api.candidate.dto.CandidateCareerEntryDto;
import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.confidentialreport.constant.ReportFailure;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.confidentialreport.model.ClaimedReport;
import app.lightmove.api.confidentialreport.model.ConfidentialReportQueued;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.ReportSources;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.core.concurrent.service.ClaimedJobDrainer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.tenant.EveryWorkspace;
import app.lightmove.api.core.tenant.TenantResolvers;
import app.lightmove.api.core.tenant.WorkspaceScope;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Drafts confidential reports one at a time: reads the sources, asks the model for the CV's facts and the evaluation's
 * missing parts, merges them, and leaves the draft for review. Woken when a draft is asked for and on a tick, walking
 * only the workspaces with one waiting. No transaction is held across a model call; the claim's heartbeat is beaten
 * before each, and a report another instance took, or the researcher discarded, is left as it is.
 */
@Slf4j
@Component
public class ConfidentialReportWorker {

    static final Duration STALE_AFTER = Duration.ofMinutes(5);

    private final ConfidentialReportClaims claims;
    private final CandidateConfidentialReportRepository reports;
    private final ReportSourceReader sources;
    private final CvFactsReader cvFacts;
    private final ReportNarrativeWriter narrative;
    private final UsageRecorder usage;
    private final TenantResolvers resolvers;
    private final EveryWorkspace workspaces;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final ClaimedJobDrainer<ClaimedReport> drainer;

    ConfidentialReportWorker(ConfidentialReportClaims claims, CandidateConfidentialReportRepository reports,
                             ReportSourceReader sources, CvFactsReader cvFacts, ReportNarrativeWriter narrative,
                             UsageRecorder usage, TenantResolvers resolvers, EveryWorkspace workspaces,
                             TransactionTemplate transactions, Clock clock) {
        this.claims = claims;
        this.reports = reports;
        this.sources = sources;
        this.cvFacts = cvFacts;
        this.narrative = narrative;
        this.usage = usage;
        this.resolvers = resolvers;
        this.workspaces = workspaces;
        this.transactions = transactions;
        this.clock = clock;
        this.drainer = new ClaimedJobDrainer<>("confidential-report", this::claimNext, this::draft,
                () -> !resolvers.workspacesWithConfidentialReportsDue(staleBefore()).isEmpty());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queued(ConfidentialReportQueued queued) {
        wake();
    }

    /** Hands the look for a waiting draft to the worker's thread and returns: the scheduler's threads are shared. */
    @Scheduled(fixedDelayString = "${lightmove.confidential-report.worker-tick:PT30S}",
            initialDelayString = "${lightmove.confidential-report.worker-tick:PT30S}")
    public void wake() {
        drainer.wake();
    }

    /** No draft is being made here: what a test waits for. */
    public boolean isIdle() {
        return drainer.isIdle();
    }

    @PreDestroy
    void stop() {
        drainer.stop();
    }

    private Optional<ClaimedReport> claimNext() {
        Instant staleBefore = staleBefore();
        for (UUID workspaceId : resolvers.workspacesWithConfidentialReportsDue(staleBefore)) {
            Optional<ClaimedReport> claimed = WorkspaceScope.call(workspaceId, () -> {
                claims.giveUpStale(workspaceId, staleBefore);
                return claims.claim(workspaceId, staleBefore);
            });
            if (claimed.isPresent()) {
                return claimed;
            }
        }
        return Optional.empty();
    }

    private void draft(ClaimedReport claimed) {
        WorkspaceScope.run(claimed.workspaceId(), () -> {
            try {
                Drafted drafted = drafted(claimed);
                if (drafted != null && finish(claimed, report -> report.drafted(drafted.draft()))
                        && drafted.modelAsked() && claimed.requestedBy() != null) {
                    usage.record(MeteredUse.of(claimed.workspaceId(), claimed.requestedBy(), claimed.projectId(),
                            UsageKind.AI_ENRICH, 1));
                }
            } catch (DraftFailedException failed) {
                log.info("Confidential report {} could not be drafted: {}", claimed.id(), failed.failure());
                finish(claimed, report -> report.failed(failed.failure()));
            } catch (RuntimeException failure) {
                if (drainer.isShuttingDown()) {
                    return;
                }
                if (failure instanceof ApiException refused
                        && refused.getCode() == ErrorCode.PERSON_PROCESSING_RESTRICTED) {
                    finish(claimed, report -> report.failed(ReportFailure.PROCESSING_RESTRICTED));
                    return;
                }
                log.error("Confidential report {} stopped unexpectedly", claimed.id(), failure);
                finish(claimed, report -> report.failed(ReportFailure.STOPPED_UNEXPECTEDLY));
            }
        });
    }

    /** Null when the claim was lost on the way: the report is someone else's now, or gone. */
    private Drafted drafted(ClaimedReport claimed) {
        ReportSources read = sources.read(claimed);
        boolean useModel = read.aiAllowed();
        CvFacts facts = CvFacts.NONE;
        if (useModel && read.hasCv()) {
            if (!claims.pulse(claimed)) {
                return null;
            }
            facts = asked(() -> cvFacts.read(read.cv().text()));
        }
        Set<NarrativePart> wanted = ReportDraftBuilder.partsToWrite(read);
        ReportNarrative written = ReportNarrative.NONE;
        if (!wanted.isEmpty()) {
            if (!claims.pulse(claimed)) {
                return null;
            }
            String career = read.hasCv() ? read.cv().text() : careerOnRecord(read);
            written = asked(() -> narrative.write(positionLine(read), wanted, career, read.transcripts(),
                    read.notes()));
        }
        boolean modelAsked = useModel && (read.hasCv() || !wanted.isEmpty());
        return new Drafted(ReportDraftBuilder.build(read, facts, written), modelAsked);
    }

    /** Fenced on the claim's token under a row lock: a report claimed again since, or discarded, is not written. */
    private boolean finish(ClaimedReport claimed, Consumer<CandidateConfidentialReport> change) {
        Boolean written = transactions.execute(status -> reports.findLockedById(claimed.id())
                .filter(report -> report.isClaimedBy(claimed.token()))
                .map(report -> {
                    change.accept(report);
                    return true;
                })
                .orElse(false));
        return Boolean.TRUE.equals(written);
    }

    private static <T> T asked(Supplier<T> call) {
        try {
            return call.get();
        } catch (DraftFailedException | ApiException passOn) {
            throw passOn;
        } catch (RuntimeException unreachable) {
            log.warn("The model could not draft a confidential report: {}", unreachable.getClass().getSimpleName());
            throw new DraftFailedException(ReportFailure.AI_UNAVAILABLE, "the model could not be reached");
        }
    }

    private static String positionLine(ReportSources read) {
        return ReportDraftBuilder.joined(", ", read.position().title(), read.position().clientName());
    }

    /** With no CV the model reads the career the record holds: titles, employers and dates, nothing else. */
    static String careerOnRecord(ReportSources read) {
        List<CandidateCareerEntryDto> career = read.candidate().career() == null ? List.of()
                : read.candidate().career();
        String lines = career.stream().filter(Objects::nonNull)
                .map(entry -> ReportDraftBuilder.joined(", ", entry.title(), entry.company(), entry.period()))
                .filter(Objects::nonNull)
                .map(line -> "- " + line)
                .collect(Collectors.joining("\n"));
        return lines.isEmpty() ? "" : "No CV was chosen. The career on the record:\n" + lines;
    }

    private Instant staleBefore() {
        return clock.instant().minus(STALE_AFTER);
    }

    private record Drafted(ReportDraft draft, boolean modelAsked) {}
}
