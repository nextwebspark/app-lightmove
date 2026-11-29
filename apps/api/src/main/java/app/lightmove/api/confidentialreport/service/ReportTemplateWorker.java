package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.TemplateReadFailure;
import app.lightmove.api.confidentialreport.model.ClaimedTemplateRead;
import app.lightmove.api.confidentialreport.model.ReportTemplateQueued;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.confidentialreport.service.TemplateMapReader.ReadTemplate;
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
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reads uploaded templates' files, one at a time per instance: woken when one is uploaded or read again, and on a tick
 * for any an instance dropped. The tagged copy is written before the row that names it, and the row is written only
 * while the claim is still this one, so a file replaced or a template deleted meanwhile is left as it is. Read again, a
 * part the admin confirmed in the last reading is kept where the new one puts a part at the same place.
 */
@Slf4j
@Component
public class ReportTemplateWorker {

    static final Duration STALE_AFTER = Duration.ofMinutes(5);

    private final ReportTemplateClaims claims;
    private final ReportTemplateVersionRepository versions;
    private final ReportTemplateFiles files;
    private final TemplateMapReader reader;
    private final TenantResolvers resolvers;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final ClaimedJobDrainer<ClaimedTemplateRead> drainer;

    ReportTemplateWorker(ReportTemplateClaims claims, ReportTemplateVersionRepository versions,
                         ReportTemplateFiles files, TemplateMapReader reader, TenantResolvers resolvers,
                         TransactionTemplate transactions, Clock clock) {
        this.claims = claims;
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
                ReadTemplate read = reader.read(original, claimed.hint());
                ReadTemplate kept = earlier == null ? read : withConfirmed(read, earlier, original);
                if (!claims.pulse(claimed)) {
                    return;
                }
                key = files.keep(claimed.workspaceId(), "tagged", kept.tagged());
                String written = key;
                if (!finish(claimed, version -> version.read(kept.mapping(), written))) {
                    files.deleteQuietly(key);
                }
            } catch (TemplateReadFailedException failed) {
                log.info("Report template {} could not be read: {}", claimed.versionId(), failed.failure());
                finish(claimed, version -> version.failed(failed.failure()));
            } catch (RuntimeException failure) {
                if (key != null) {
                    files.deleteQuietly(key);
                }
                if (drainer.isShuttingDown()) {
                    return;
                }
                log.error("Report template {} stopped unexpectedly", claimed.versionId(), failure);
                finish(claimed, version -> version.failed(TemplateReadFailure.STOPPED_UNEXPECTEDLY));
            }
        });
    }

    /** The admin's confirmed parts, where the new reading has a part at the same place, then tagged again. */
    private ReadTemplate withConfirmed(ReadTemplate read, TemplateMapping earlier, byte[] original) {
        Map<String, TemplatePart> confirmed = earlier.parts().stream().filter(TemplatePart::confirmed)
                .collect(Collectors.toMap(ReportTemplateWorker::placeOf, Function.identity(), (first, later) -> first));
        if (confirmed.isEmpty()) {
            return read;
        }
        List<TemplatePart> parts = read.mapping().parts().stream()
                .map(part -> {
                    TemplatePart kept = confirmed.get(placeOf(part));
                    return kept == null ? part : new TemplatePart(part.id(), kept.paragraph(), kept.replace(),
                            kept.kind(), kept.field(), kept.label(), kept.instruction(), kept.ifEmpty(), kept.asks(),
                            kept.guidance(), kept.drops(), kept.sure(), true);
                })
                .toList();
        return reader.tagged(original, read.mapping().withParts(ignored -> parts));
    }

    private static String placeOf(TemplatePart part) {
        return part.paragraph() + "|" + (part.replace() == null ? "" : part.replace());
    }

    private boolean finish(ClaimedTemplateRead claimed, Consumer<ReportTemplateVersion> change) {
        Boolean written = transactions.execute(status -> versions
                .findLockedByIdAndWorkspaceId(claimed.versionId(), claimed.workspaceId())
                .filter(version -> version.isClaimedBy(claimed.token()))
                .map(version -> {
                    change.accept(version);
                    versions.saveAndFlush(version);
                    return true;
                })
                .orElse(false));
        return Boolean.TRUE.equals(written);
    }

    private Instant staleBefore() {
        return clock.instant().minus(STALE_AFTER);
    }
}
