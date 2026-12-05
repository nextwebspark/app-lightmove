package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportStatus;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.tenant.EveryWorkspace;
import app.lightmove.api.core.tenant.TenantResolvers;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A draft nobody has changed for {@code lightmove.retention.confidential-report-drafts-after} expires (V275). One never
 * created goes with its row; one started over a created report goes alone, and the row is that report again, with no
 * draft, so a Keep or Create still open on it is refused as not ready. A draft being made is left to its worker.
 */
@Slf4j
@Component
public class ConfidentialReportDraftExpiry {

    private final NamedParameterJdbcTemplate jdbc;
    private final EveryWorkspace workspaces;
    private final TenantResolvers resolvers;
    private final Clock clock;
    private final Duration expiresAfter;

    public ConfidentialReportDraftExpiry(NamedParameterJdbcTemplate jdbc, EveryWorkspace workspaces,
                                         TenantResolvers resolvers, Clock clock, LightMoveProperties properties) {
        this.jdbc = jdbc;
        this.workspaces = workspaces;
        this.resolvers = resolvers;
        this.clock = clock;
        this.expiresAfter = properties.retention().confidentialReportDraftsAfter();
    }

    /** When the report's draft expires; null where it does not: none yet, being made, or created. */
    public @Nullable Instant expiresAtOf(CandidateConfidentialReport report) {
        boolean expires = report.getStatus() == ReportStatus.REVIEW || report.getStatus() == ReportStatus.FAILED;
        return expires ? report.getDraftChangedAt().plus(expiresAfter) : null;
    }

    @Scheduled(fixedDelayString = "${lightmove.retention.sweep-interval}",
            initialDelayString = "${lightmove.retention.sweep-interval}")
    public void scheduledExpiry() {
        expireAt(clock.instant());
    }

    public int expireAt(Instant now) {
        Instant cutoff = now.minus(expiresAfter);
        int expired = workspaces.sum(resolvers.workspacesWithConfidentialReportDraftsExpired(cutoff),
                workspaceId -> expireIn(workspaceId, cutoff));
        if (expired > 0) {
            log.info("Expired {} confidential report drafts unchanged since {}", expired, cutoff);
        }
        return expired;
    }

    private int expireIn(UUID workspaceId, Instant cutoff) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("cutoff", Timestamp.from(cutoff));
        int deleted = jdbc.update("""
                DELETE FROM app_lm_confidential_report
                 WHERE workspace_id = :workspaceId AND status IN ('REVIEW', 'FAILED')
                   AND person_document_id IS NULL AND draft_changed_at < :cutoff
                """, parameters);
        int reverted = jdbc.update("""
                UPDATE app_lm_confidential_report
                   SET status = 'CREATED', draft = NULL, failure = NULL, version = version + 1
                 WHERE workspace_id = :workspaceId AND status IN ('REVIEW', 'FAILED')
                   AND person_document_id IS NOT NULL AND draft_changed_at < :cutoff
                """, parameters);
        return deleted + reverted;
    }
}
