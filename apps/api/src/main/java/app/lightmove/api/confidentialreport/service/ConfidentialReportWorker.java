package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.joined;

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
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplatePartJob;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.core.concurrent.service.ClaimedJobDrainer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.tenant.TenantResolvers;
import app.lightmove.api.core.tenant.WorkspaceScope;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
 * Drafts confidential reports one at a time, woken when one is asked for and on a tick. No transaction is held across a
 * model call; before each, the claim's heartbeat is beaten and the person's restriction read again.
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
    private final TemplatePartsWriter templateParts;
    private final ReportTemplateRepository templates;
    private final ReportTemplateVersionRepository templateVersions;
    private final ReportAttachments attachments;
    private final UsageRecorder usage;
    private final TenantResolvers resolvers;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final ClaimedJobDrainer<ClaimedReport> drainer;

    ConfidentialReportWorker(ConfidentialReportClaims claims, CandidateConfidentialReportRepository reports,
                             ReportSourceReader sources, CvFactsReader cvFacts, ReportNarrativeWriter narrative,
                             TemplatePartsWriter templateParts, ReportTemplateRepository templates,
                             ReportTemplateVersionRepository templateVersions, ReportAttachments attachments,
                             UsageRecorder usage, TenantResolvers resolvers, TransactionTemplate transactions,
                             Clock clock) {
        this.claims = claims;
        this.reports = reports;
        this.sources = sources;
        this.cvFacts = cvFacts;
        this.narrative = narrative;
        this.templateParts = templateParts;
        this.templates = templates;
        this.templateVersions = templateVersions;
        this.attachments = attachments;
        this.usage = usage;
        this.resolvers = resolvers;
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
            ModelAsked asked = new ModelAsked();
            try {
                ReportDraft drafted = drafted(claimed, asked);
                if (drafted != null && finish(claimed, asked, report -> report.drafted(drafted))
                        && asked.any() && claimed.requestedBy() != null) {
                    usage.record(MeteredUse.of(claimed.workspaceId(), claimed.requestedBy(), claimed.projectId(),
                            UsageKind.AI_ENRICH, 1));
                }
            } catch (DraftFailedException failed) {
                log.info("Confidential report {} could not be drafted: {}", claimed.id(), failed.failure());
                finish(claimed, asked, report -> report.failed(failed.failure()));
            } catch (RuntimeException failure) {
                if (drainer.isShuttingDown()) {
                    return;
                }
                if (failure instanceof ApiException refused
                        && refused.getCode() == ErrorCode.PERSON_PROCESSING_RESTRICTED) {
                    finish(claimed, asked, report -> report.failed(ReportFailure.PROCESSING_RESTRICTED));
                    return;
                }
                log.error("Confidential report {} stopped unexpectedly", claimed.id(), failure);
                finish(claimed, asked, report -> report.failed(ReportFailure.STOPPED_UNEXPECTEDLY));
            }
        });
    }

    /** Null when the claim was lost on the way: the report is someone else's now, or gone. */
    private ReportDraft drafted(ClaimedReport claimed, ModelAsked asked) {
        ReportSources read = sources.read(claimed);
        CvFacts facts = CvFacts.NONE;
        if (read.aiAllowed() && read.hasCv()) {
            if (!stillOurs(claimed)) {
                return null;
            }
            asked.cvFacts = true;
            facts = asked(() -> cvFacts.read(read.cv().text()));
        }
        Set<NarrativePart> wanted = ReportDraftBuilder.partsToWrite(read);
        ReportNarrative written = ReportNarrative.NONE;
        if (!wanted.isEmpty()) {
            if (!stillOurs(claimed)) {
                return null;
            }
            asked.narrative = true;
            written = asked(() -> read.hasCv()
                    ? narrative.write(positionLine(read), wanted, read.cv().text(), read.transcripts(), read.notes())
                    : narrative.writeWithoutCv(positionLine(read), wanted, careerOnRecord(read), read.transcripts(),
                            read.notes()));
        }
        ReportDraft draft = ReportDraftBuilder.build(read, facts, written).withAttachments(
                attachments.defaultsFor(claimed.workspaceId(), claimed.personId(), claimed.cvVersionId()));
        return claimed.templateVersionId() == null ? draft : withTemplateParts(claimed, read, draft, asked);
    }

    /**
     * The parts the firm's template asks for, each in its place and written where the AI may; null when the claim was
     * lost on the way.
     */
    private ReportDraft withTemplateParts(ClaimedReport claimed, ReportSources read, ReportDraft draft,
                                          ModelAsked asked) {
        Optional<ReportTemplateVersion> pinned = templateVersions
                .findByIdAndWorkspaceId(claimed.templateVersionId(), claimed.workspaceId())
                .filter(version -> version.getMapping() != null && version.getOutline() != null);
        if (pinned.isEmpty()) {
            return draft;
        }
        ReportTemplateVersion version = pinned.get();
        List<TemplateWrittenParts.Place> places = TemplateWrittenParts.placesOf(version.getMapping(),
                version.getOutline());
        ReportDraft placed = TemplateWrittenParts.placed(draft, TemplateWrittenParts.storedOf(places));
        List<TemplatePartJob> jobs = TemplateWrittenParts.jobsOf(placed, places);
        if (!read.aiAllowed() || jobs.isEmpty()) {
            return placed;
        }
        if (!stillOurs(claimed)) {
            return null;
        }
        String language = templates.findByIdAndWorkspaceId(version.getTemplateId(), claimed.workspaceId())
                .map(ReportTemplate::getLanguage).orElse("en");
        asked.templateParts = true;
        try {
            Map<String, WrittenPart> answers = asked(() -> read.hasCv()
                    ? templateParts.write(positionLine(read), language, jobs, read.cv().text(), read.transcripts(),
                            read.notes())
                    : templateParts.writeWithoutCv(positionLine(read), language, jobs, careerOnRecord(read),
                            read.transcripts(), read.notes()));
            return TemplateWrittenParts.written(placed, answers);
        } catch (DraftFailedException unreachable) {
            if (unreachable.failure() != ReportFailure.AI_UNAVAILABLE) {
                throw unreachable;
            }
            log.info("The template parts were left to the researcher: the model could not be reached");
            return placed;
        }
    }

    /** Throws for a person restricted since the draft began; false when the claim is no longer this one. */
    private boolean stillOurs(ClaimedReport claimed) {
        if (!claims.pulse(claimed)) {
            return false;
        }
        sources.refuseIfRestricted(claimed);
        return true;
    }

    /**
     * Fenced on the claim's token under a row lock: a report claimed again since, or discarded, is not written. What
     * the model was asked is written either way, drafted or failed, for the subject access export.
     */
    private boolean finish(ClaimedReport claimed, ModelAsked asked, Consumer<CandidateConfidentialReport> change) {
        Boolean written = transactions.execute(status -> reports
                .findLockedByIdAndWorkspaceId(claimed.id(), claimed.workspaceId())
                .filter(report -> report.isClaimedBy(claimed.token()))
                .map(report -> {
                    report.modelAsked(asked.cvFacts, asked.narrative, asked.templateParts);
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
        return joined(", ", read.position().title(), read.position().clientName());
    }

    /** With no CV the model reads the career the record holds: titles, employers and dates, nothing else. */
    static String careerOnRecord(ReportSources read) {
        List<CandidateCareerEntryDto> career = read.candidate().career() == null ? List.of()
                : read.candidate().career();
        return career.stream().filter(Objects::nonNull)
                .map(entry -> joined(", ", entry.title(), entry.company(), entry.period()))
                .filter(Objects::nonNull)
                .map(line -> "- " + line)
                .collect(Collectors.joining("\n"));
    }

    private Instant staleBefore() {
        return clock.instant().minus(STALE_AFTER);
    }

    /** Which reads went to the model, whatever it answered. */
    private static final class ModelAsked {
        private boolean cvFacts;
        private boolean narrative;
        private boolean templateParts;

        private boolean any() {
            return cvFacts || narrative || templateParts;
        }
    }
}
