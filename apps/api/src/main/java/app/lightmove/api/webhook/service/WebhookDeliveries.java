package app.lightmove.api.webhook.service;

import app.lightmove.api.webhook.model.WebhookDeliveryRow;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The deliveries table, in SQL: written inside the change's own transaction, claimed with {@code SKIP LOCKED} so two
 * instances never send one twice, and each outcome recorded after the send. Every statement runs under the caller's
 * workspace scope, so row-level security holds it to that workspace.
 */
@Component
@RequiredArgsConstructor
public class WebhookDeliveries {

    private static final String COLUMNS = "id, endpoint_id, event_id, event_type, payload::text, status, attempts, "
            + "last_status_code, last_error, created_at, delivered_at";

    private final JdbcTemplate jdbc;

    public void enqueue(UUID workspaceId, UUID endpointId, UUID eventId, String eventType, String payload,
                        Instant at) {
        jdbc.update("""
                INSERT INTO app_lm_webhook_delivery (workspace_id, endpoint_id, event_id, event_type, payload,
                                                     next_attempt_at, created_at)
                VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)""",
                workspaceId, endpointId, eventId, eventType, payload, Timestamp.from(at), Timestamp.from(at));
    }

    /** Claims up to {@code limit} due rows; a claim lapses after {@code lease}, so a send cut short runs again. */
    public List<WebhookDeliveryRow> claimDue(UUID workspaceId, Instant now, Duration lease, int limit) {
        return jdbc.query("""
                UPDATE app_lm_webhook_delivery SET status = 'SENDING', attempts = attempts + 1, next_attempt_at = ?
                 WHERE id IN (SELECT id FROM app_lm_webhook_delivery
                               WHERE workspace_id = ? AND status IN ('PENDING', 'SENDING') AND next_attempt_at <= ?
                               ORDER BY next_attempt_at LIMIT ? FOR UPDATE SKIP LOCKED)
                RETURNING""" + " " + COLUMNS, WebhookDeliveries::row,
                Timestamp.from(now.plus(lease)), workspaceId, Timestamp.from(now), limit);
    }

    public void delivered(UUID id, int statusCode, Instant at) {
        jdbc.update("""
                UPDATE app_lm_webhook_delivery SET status = 'DELIVERED', last_status_code = ?, last_error = NULL,
                       delivered_at = ? WHERE id = ?""", statusCode, Timestamp.from(at), id);
    }

    public void retryAt(UUID id, Integer statusCode, String error, Instant next) {
        jdbc.update("""
                UPDATE app_lm_webhook_delivery SET status = 'PENDING', last_status_code = ?, last_error = ?,
                       next_attempt_at = ? WHERE id = ?""", statusCode, error, Timestamp.from(next), id);
    }

    public void gaveUp(UUID id, Integer statusCode, String error) {
        jdbc.update("""
                UPDATE app_lm_webhook_delivery SET status = 'FAILED', last_status_code = ?, last_error = ?
                 WHERE id = ?""", statusCode, error, id);
    }

    public List<WebhookDeliveryRow> recentOf(UUID endpointId, Instant since, int limit) {
        return jdbc.query("SELECT " + COLUMNS + " FROM app_lm_webhook_delivery WHERE endpoint_id = ? "
                        + "AND created_at >= ? ORDER BY created_at DESC LIMIT ?", WebhookDeliveries::row,
                endpointId, Timestamp.from(since), limit);
    }

    public Optional<WebhookDeliveryRow> latestOf(UUID endpointId) {
        return recentOf(endpointId, Instant.EPOCH, 1).stream().findFirst();
    }

    /** The same event, sent again as a new delivery with its own attempts; its event id is kept for deduping. */
    public boolean redeliver(UUID endpointId, UUID deliveryId, Instant at) {
        return jdbc.update("""
                INSERT INTO app_lm_webhook_delivery (workspace_id, endpoint_id, event_id, event_type, payload,
                                                     next_attempt_at, created_at)
                SELECT workspace_id, endpoint_id, event_id, event_type, payload, ?, ?
                  FROM app_lm_webhook_delivery WHERE id = ? AND endpoint_id = ?""",
                Timestamp.from(at), Timestamp.from(at), deliveryId, endpointId) == 1;
    }

    public int purgeBefore(Instant before) {
        Integer purged = jdbc.queryForObject("SELECT app_lm_purge_old_webhook_deliveries(?)", Integer.class,
                Timestamp.from(before));
        return purged == null ? 0 : purged;
    }

    private static WebhookDeliveryRow row(ResultSet rs, int rowNum) throws SQLException {
        Timestamp delivered = rs.getTimestamp("delivered_at");
        int code = rs.getInt("last_status_code");
        Integer lastStatusCode = rs.wasNull() ? null : code;
        return new WebhookDeliveryRow(rs.getObject("id", UUID.class), rs.getObject("endpoint_id", UUID.class),
                rs.getObject("event_id", UUID.class), rs.getString("event_type"), rs.getString("payload"),
                rs.getString("status"), rs.getInt("attempts"), lastStatusCode, rs.getString("last_error"),
                rs.getTimestamp("created_at").toInstant(), delivered == null ? null : delivered.toInstant());
    }
}
