package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.PrivacyRequestsFallingDue;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.tenant.EveryWorkspace;
import app.lightmove.api.core.tenant.TenantResolvers;
import app.lightmove.api.workspace.service.DateTimePreferenceService;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reminds the admins once of each open privacy request falling due within the week, counted in the workspace's own
 * days. One already overdue is never reminded: the list draws it red. Claimed with {@code SKIP LOCKED}, a workspace
 * at a time, and announced together once the claim commits.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = DataProtectionSettings.SWITCH, havingValue = "true")
public class PrivacyRequestDueScanner {

    static final int REMIND_DAYS_AHEAD = 7;
    private static final int BATCH = 500;

    private final NamedParameterJdbcTemplate jdbc;
    private final EveryWorkspace workspaces;
    private final TenantResolvers resolvers;
    private final DateTimePreferenceService dateTimePreferences;
    private final TransactionTemplate transactions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Scheduled(cron = "${lightmove.notifications.due-scan}", zone = "UTC")
    public void scheduledScan() {
        scanAt(clock.instant());
    }

    /** The transaction is the template's: the scheduled call is a self-invocation, and an annotation would be inert. */
    public int scanAt(Instant now) {
        LocalDate utcToday = now.atZone(ZoneOffset.UTC).toLocalDate();
        List<UUID> withRequestsDue = resolvers.workspacesWithPrivacyRequestsDue(utcToday.minusDays(1),
                utcToday.plusDays(REMIND_DAYS_AHEAD + 1));
        return workspaces.sum(withRequestsDue, workspaceId -> {
            Integer announced = transactions.execute(status -> claimAndAnnounce(workspaceId, now));
            return announced == null ? 0 : announced;
        });
    }

    private int claimAndAnnounce(UUID workspaceId, Instant now) {
        LocalDate today = now.atZone(dateTimePreferences.workspaceDefaultsOf(workspaceId).zone()).toLocalDate();
        List<PrivacyRequestsFallingDue.Request> due = jdbc.query("""
                UPDATE app_lm_privacy_request SET reminded_at = :now
                 WHERE id IN (SELECT id FROM app_lm_privacy_request
                               WHERE workspace_id = :workspaceId AND answered_at IS NULL AND reminded_at IS NULL
                                 AND person_id IS NOT NULL AND due_on BETWEEN :today AND :until
                               ORDER BY due_on LIMIT :batch FOR UPDATE SKIP LOCKED)
                RETURNING id, person_id, due_on
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("today", Date.valueOf(today))
                .addValue("until", Date.valueOf(today.plusDays(REMIND_DAYS_AHEAD)))
                .addValue("now", Timestamp.from(now))
                .addValue("batch", BATCH), (row, index) -> new PrivacyRequestsFallingDue.Request(
                row.getObject("id", UUID.class), row.getObject("person_id", UUID.class),
                row.getObject("due_on", LocalDate.class)));
        if (!due.isEmpty()) {
            events.publishEvent(new PrivacyRequestsFallingDue(workspaceId, due));
        }
        return due.size();
    }
}
