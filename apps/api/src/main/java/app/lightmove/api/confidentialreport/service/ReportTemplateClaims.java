package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ClaimedTemplateRead;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** The reading worker's claims on the template file table, in SQL, each in the caller's workspace scope. */
@Component
@RequiredArgsConstructor
class ReportTemplateClaims {

    static final int MAX_CLAIMS = 3;

    private final JdbcTemplate jdbc;

    /** The next file of the workspace waiting to be read, or one an instance stopped beating on. */
    Optional<ClaimedTemplateRead> claim(UUID workspaceId, Instant staleBefore) {
        UUID token = UUID.randomUUID();
        List<ClaimedTemplateRead> claimed = jdbc.query("""
                UPDATE app_lm_report_template_version
                   SET read_status = 'READING', claim_token = ?, claims = claims + 1, heartbeat_at = now()
                 WHERE id = (SELECT id FROM app_lm_report_template_version
                              WHERE workspace_id = ? AND claims < ?
                                AND (read_status = 'QUEUED' OR (read_status = 'READING' AND heartbeat_at < ?))
                              ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id, workspace_id, template_id, original_storage_key, hint, requested_by
                """, (row, index) -> new ClaimedTemplateRead(row.getObject("id", UUID.class),
                        row.getObject("workspace_id", UUID.class), row.getObject("template_id", UUID.class),
                        row.getString("original_storage_key"), row.getString("hint"),
                        row.getObject("requested_by", UUID.class), token),
                token, workspaceId, MAX_CLAIMS, Timestamp.from(staleBefore));
        return claimed.stream().findFirst();
    }

    /** Files an instance stopped on three times over: given up, so the admin can read them again. */
    int giveUpStale(UUID workspaceId, Instant staleBefore) {
        return jdbc.update("""
                UPDATE app_lm_report_template_version
                   SET read_status = 'FAILED', read_failure = 'STOPPED_UNEXPECTEDLY', claim_token = NULL
                 WHERE workspace_id = ? AND read_status = 'READING' AND heartbeat_at < ? AND claims >= ?
                """, workspaceId, Timestamp.from(staleBefore), MAX_CLAIMS);
    }

    /** False when another instance has taken the file, or its template was deleted. */
    boolean pulse(ClaimedTemplateRead read) {
        return jdbc.update("""
                UPDATE app_lm_report_template_version SET heartbeat_at = now()
                 WHERE id = ? AND read_status = 'READING' AND claim_token = ?
                """, read.versionId(), read.token()) == 1;
    }
}
