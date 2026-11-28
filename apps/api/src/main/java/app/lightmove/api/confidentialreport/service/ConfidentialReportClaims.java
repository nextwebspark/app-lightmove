package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ClaimedReport;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The worker's side of the report table, in SQL: a claim skips a row another instance holds, a stale claim is taken
 * again, and one taken three times over is given up. Every statement runs in the caller's workspace scope.
 */
@Component
@RequiredArgsConstructor
class ConfidentialReportClaims {

    static final int MAX_CLAIMS = 3;

    private final JdbcTemplate jdbc;

    /** The next report of the workspace waiting its turn, or one an instance stopped beating on. */
    Optional<ClaimedReport> claim(UUID workspaceId, Instant staleBefore) {
        UUID token = UUID.randomUUID();
        List<ClaimedReport> claimed = jdbc.query("""
                UPDATE app_lm_confidential_report
                   SET status = 'RUNNING', claim_token = ?, claims = claims + 1, heartbeat_at = now()
                 WHERE id = (SELECT id FROM app_lm_confidential_report
                              WHERE workspace_id = ? AND claims < ?
                                AND (status = 'QUEUED' OR (status = 'RUNNING' AND heartbeat_at < ?))
                              ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id, workspace_id, project_id, person_id, candidate_id, cv_version_id, requested_by
                """, (row, index) -> new ClaimedReport(row.getObject("id", UUID.class),
                        row.getObject("workspace_id", UUID.class), row.getObject("project_id", UUID.class),
                        row.getObject("person_id", UUID.class), row.getObject("candidate_id", UUID.class),
                        row.getObject("cv_version_id", UUID.class), row.getObject("requested_by", UUID.class), token),
                token, workspaceId, MAX_CLAIMS, Timestamp.from(staleBefore));
        return claimed.stream().findFirst();
    }

    /** Reports an instance stopped on three times over: given up, so the researcher can try again. */
    int giveUpStale(UUID workspaceId, Instant staleBefore) {
        return jdbc.update("""
                UPDATE app_lm_confidential_report
                   SET status = 'FAILED', failure = 'STOPPED_UNEXPECTEDLY', claim_token = NULL
                 WHERE workspace_id = ? AND status = 'RUNNING' AND heartbeat_at < ? AND claims >= ?
                """, workspaceId, Timestamp.from(staleBefore), MAX_CLAIMS);
    }

    /** Says the worker is still on it; false when another instance has taken the report, or it was discarded. */
    boolean pulse(ClaimedReport report) {
        return jdbc.update("""
                UPDATE app_lm_confidential_report SET heartbeat_at = now()
                 WHERE id = ? AND status = 'RUNNING' AND claim_token = ?
                """, report.id(), report.token()) == 1;
    }
}
