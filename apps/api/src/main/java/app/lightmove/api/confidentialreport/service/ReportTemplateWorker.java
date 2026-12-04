package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.TemplateReadFailure;
import app.lightmove.api.confidentialreport.model.ClaimedTemplateRead;
import app.lightmove.api.confidentialreport.model.ReportTemplateQueued;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TaggedTemplate;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.repository.ReportTemplateRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.core.concurrent.service.ClaimedJobDrainer;
import app.lightmove.api.core.tenant.TenantResolvers;
import app.lightmove.api.core.tenant.WorkspaceScope;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reads uploaded templates' files, one at a time per instance. A row is written only while the claim is still this one,
 * and read again, a part the admin confirmed is kept where the new reading puts a part at the same place.
 */
@Slf4j
@Component
public class ReportTemplateWorker {

    static final Duration STALE_AFTER = Duration.ofMinutes(5);

    private final ReportTemplateClaims claims;
    private final ReportTemplateRepository templates;
    private final ReportTemplateVersionRepository versions;
    private final ReportTemplateFiles files;
    private final TemplateMapReader reader;
    private final TenantResolvers resolvers;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final ClaimedJobDrainer<ClaimedTemplateRead> drainer;

    ReportTemplateWorker(ReportTemplateClaims claims, ReportTemplateRepository templates,
                         ReportTemplateVersionRepository versions, ReportTemplateFiles files, TemplateMapReader reader,
                         TenantResolvers resolvers, TransactionTemplate transactions, Clock clock) {
        this.claims = claims;
        this.templates = templates;
        this.versions = versions;
        this.files = files;
        this.reader = reader;
        this.resolvers = resolvers;
        this.transactions = transactions;
        this.clock = clock;
        this.drainer = new ClaimedJobDrainer<>("report-template", this::claimNext, this::read,
                () -> !resolvers.workspacesWithReportTemplatesDue(staleBefore()).isEmpty());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queued(ReportTemplateQueued queued) {
        wake();
    }

    @Scheduled(fixedDelayString = "${lightmove.confidential-report.worker-tick:PT30S}",
            initialDelayString = "${lightmove.confidential-report.worker-tick:PT30S}")
    public void wake() {
        drainer.wake();
    }

    /** No template is being read here: what a test waits for. */
    public boolean isIdle() {
        return drainer.isIdle();
    }

    @PreDestroy
    void stop() {
        drainer.stop();
    }

    private Optional<ClaimedTemplateRead> claimNext() {
        Instant staleBefore = staleBefore();
        for (UUID workspaceId : resolvers.workspacesWithReportTemplatesDue(staleBefore)) {
            Optional<ClaimedTemplateRead> claimed = WorkspaceScope.call(workspaceId, () -> {
                claims.giveUpStale(workspaceId, staleBefore);
                return claims.claim(workspaceId, staleBefore);
            });
            if (claimed.isPresent()) {
                return claimed;
            }
        }
        return Optional.empty();
    }

    private void read(ClaimedTemplateRead claimed) {
        WorkspaceScope.run(claimed.workspaceId(), () -> {
            String key = null;
            try {
                TemplateMapping earlier = versions.findByIdAndWorkspaceId(claimed.versionId(), claimed.workspaceId())
                        .map(ReportTemplateVersion::getMapping).orElse(null);
                byte[] original = files.read(claimed.originalStorageKey());
                TemplateMapping mapped = reader.mapped(original, claimed.hint());
                TaggedTemplate read = reader.tagged(original, earlier == null ? mapped : withConfirmed(mapped, earlier));
                if (!claims.pulse(claimed)) {
                    return;
                }
                key = files.keep(claimed.workspaceId(), "tagged", read.tagged());
                Kept kept = keep(claimed, read.mapping(), key);
                if (!kept.written()) {
                    files.deleteQuietly(key);
                    return;
                }
                if (kept.unnamed() != null && !kept.unnamed().equals(claimed.originalStorageKey())) {
                    files.deleteQuietly(kept.unnamed());
                }
                if (earlier == null) {
                    speaksAsRead(claimed, read.mapping().language());
                }
            } catch (TemplateReadFailedException failed) {
                log.info("Report template {} could not be read: {}", claimed.versionId(), failed.failure());
                fail(claimed, failed.failure());
            } catch (RuntimeException failure) {
                if (key != null) {
                    files.deleteQuietly(key);
                }
                if (drainer.isShuttingDown()) {
                    return;
                }
                log.error("Report template {} stopped unexpectedly", claimed.versionId(), failure);
                fail(claimed, TemplateReadFailure.STOPPED_UNEXPECTEDLY);
            }
        });
    }

    /**
     * The admin's confirmed parts, where the new reading has a part at the same place, and their word on the template's
     * leftover text, which the tagging matches to the paragraphs still left.
     */
    private static TemplateMapping withConfirmed(TemplateMapping read, TemplateMapping earlier) {
        Map<String, TemplatePart> confirmed = earlier.parts().stream().filter(TemplatePart::confirmed)
                .collect(Collectors.toMap(ReportTemplateWorker::placeOf, Function.identity(), (first, later) -> first));
        if (confirmed.isEmpty()) {
            return read.withLeftovers(earlier.leftovers());
        }
        List<TemplatePart> parts = read.parts().stream()
                .map(part -> Optional.ofNullable(confirmed.get(placeOf(part)))
                        .map(kept -> kept.renumbered(part.id())).orElse(part))
                .toList();
        return read.withParts(ignored -> TemplateMapChecks.withoutFilledDrops(parts)).withLeftovers(earlier.leftovers());
    }

    private static String placeOf(TemplatePart part) {
        return part.paragraph() + "|" + (part.replace() == null ? "" : part.replace());
    }

    /** The reading kept on the row, and the tagged copy it named before, which no row names now. */
    private Kept keep(ClaimedTemplateRead claimed, TemplateMapping mapping, String key) {
        Kept kept = transactions.execute(status -> versions
                .findLockedByIdAndWorkspaceId(claimed.versionId(), claimed.workspaceId())
                .filter(version -> version.isClaimedBy(claimed.token()))
                .map(version -> {
                    String before = version.getTaggedStorageKey();
                    version.read(mapping, key);
                    versions.saveAndFlush(version);
                    return new Kept(true, before);
                })
                .orElse(new Kept(false, null)));
        return kept == null ? new Kept(false, null) : kept;
    }

    private void fail(ClaimedTemplateRead claimed, TemplateReadFailure why) {
        transactions.executeWithoutResult(status -> versions
                .findLockedByIdAndWorkspaceId(claimed.versionId(), claimed.workspaceId())
                .filter(version -> version.isClaimedBy(claimed.token()))
                .ifPresent(version -> {
                    version.failed(why);
                    versions.saveAndFlush(version);
                }));
    }

    /** A file's first reading names its language; an admin may change it after, and reading again keeps theirs. */
    private void speaksAsRead(ClaimedTemplateRead claimed, String language) {
        transactions.executeWithoutResult(status -> templates
                .findLockedByIdAndWorkspaceId(claimed.templateId(), claimed.workspaceId())
                .filter(template -> claimed.versionId().equals(template.getCurrentVersionId()))
                .ifPresent(template -> {
                    template.speaks(language);
                    templates.saveAndFlush(template);
                }));
    }

    private record Kept(boolean written, @Nullable String unnamed) {}

    private Instant staleBefore() {
        return clock.instant().minus(STALE_AFTER);
    }
}
