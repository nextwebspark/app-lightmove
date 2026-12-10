package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.PrivacyRequestFallingDue;
import app.lightmove.api.core.tenant.EveryWorkspace;
import app.lightmove.api.core.tenant.TenantResolvers;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reminds the admins once of each open privacy request a week from its due date, or later if it was logged later
 * than that; claimed with {@code SKIP LOCKED}, a workspace at a time, and announced once the claim commits.
 */
@Component
@RequiredArgsConstructor
public class PrivacyRequestDueScanner {

    private static final int REMIND_DAYS_AHEAD = 7;
    private static final int BATCH = 500;

    private final NamedParameterJdbcTemplate jdbc;
    private final EveryWorkspace workspaces;
    private final TenantResolvers resolvers;
    private final TransactionTemplate transactions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Scheduled(cron = "${lightmove.notifications.due-scan}", zone = "UTC")
    public void scheduledScan() {
        scanAt(clock.instant());
    }

    /** The transaction is the template's: the scheduled call is a self-invocation, and an annotation would be inert. */
    public int scanAt(Instant now) {
        LocalDate until = now.atZone(ZoneOffset.UTC).toLocalDate().plusDays(REMIND_DAYS_AHEAD);
        List<UUID> withRequestsDue = resolvers.workspacesWithPrivacyRequestsDue(until);
        return workspaces.sum(withRequestsDue, workspaceId -> {
            Integer announced = transactions.execute(status -> claimAndAnnounce(workspaceId, until, now));
            return announced == null ? 0 : announced;
        });
    }

    private int claimAndAnnounce(UUID workspaceId, LocalDate until, Instant now) {
        List<PrivacyRequestFallingDue> due = jdbc.query("""
                UPDATE app_lm_privacy_request SET reminded_at = :now
                 WHERE id IN (SELECT id FROM app_lm_privacy_request
                               WHERE workspace_id = :workspaceId AND answered_at IS NULL AND reminded_at IS NULL
                                 AND person_id IS NOT NULL AND due_on <= :until
                               ORDER BY due_on LIMIT :batch FOR UPDATE SKIP LOCKED)
                RETURNING id, person_id, due_on
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("until", Date.valueOf(until))
                .addValue("now", Timestamp.from(now))
                .addValue("batch", BATCH), (row, index) -> new PrivacyRequestFallingDue(workspaceId,
                row.getObject("id", UUID.class), row.getObject("person_id", UUID.class),
                row.getObject("due_on", LocalDate.class)));
        due.forEach(events::publishEvent);
        return due.size();
    }
}
