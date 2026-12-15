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
    /** The log never answers a payload, so it never reads one. */
    private static final String LOG_COLUMNS = "id, endpoint_id, event_id, event_type, NULL AS payload, status, "
            + "attempts, last_status_code, last_error, created_at, delivered_at";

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

    // Each outcome is fenced on the claim it answers (still SENDING, same attempt): a late answer to a claim that
    // lapsed and was taken again never overwrites the newer claim's outcome.
    private static final String CLAIMED = " WHERE id = ? AND status = 'SENDING' AND attempts = ?";

    public boolean delivered(WebhookDeliveryRow claim, int statusCode, Instant at) {
        return jdbc.update("UPDATE app_lm_webhook_delivery SET status = 'DELIVERED', last_status_code = ?, "
                + "last_error = NULL, delivered_at = ?" + CLAIMED, statusCode, Timestamp.from(at), claim.id(),
                claim.attempts()) == 1;
    }

    public boolean retryAt(WebhookDeliveryRow claim, Integer statusCode, String error, Instant next) {
        return jdbc.update("UPDATE app_lm_webhook_delivery SET status = 'PENDING', last_status_code = ?, "
                + "last_error = ?, next_attempt_at = ?" + CLAIMED, statusCode, error, Timestamp.from(next), claim.id(),
                claim.attempts()) == 1;
    }

    public boolean gaveUp(WebhookDeliveryRow claim, Integer statusCode, String error) {
        return jdbc.update("UPDATE app_lm_webhook_delivery SET status = 'FAILED', last_status_code = ?, "
                + "last_error = ?" + CLAIMED, statusCode, error, claim.id(), claim.attempts()) == 1;
    }

    /** Atomic, so two instances answering deliveries to one endpoint never lose a count to a version check. */
    public void endpointDelivered(UUID endpointId) {
        jdbc.update("UPDATE app_lm_webhook_endpoint SET consecutive_failures = 0 WHERE id = ? "
                + "AND consecutive_failures <> 0", endpointId);
    }

    /** Counts a failure; answers whether this one switched the endpoint off. */
    public boolean endpointFailed(UUID endpointId, int disableAfter) {
        List<Boolean> switched = jdbc.query("""
                UPDATE app_lm_webhook_endpoint SET consecutive_failures = consecutive_failures + 1,
                       status = CASE WHEN status = 'ACTIVE' AND consecutive_failures + 1 >= ? THEN 'DISABLED'
                                     ELSE status END
                 WHERE id = ?
                RETURNING status = 'DISABLED' AND consecutive_failures = ?""",
                (rs, rowNum) -> rs.getBoolean(1), disableAfter, endpointId, disableAfter);
        return !switched.isEmpty() && switched.getFirst();
    }

    public List<WebhookDeliveryRow> recentOf(UUID endpointId, Instant since, int limit) {
        return jdbc.query("SELECT " + LOG_COLUMNS + " FROM app_lm_webhook_delivery WHERE endpoint_id = ? "
                        + "AND created_at >= ? ORDER BY created_at DESC LIMIT ?", WebhookDeliveries::row,
                endpointId, Timestamp.from(since), limit);
    }

    public Optional<WebhookDeliveryRow> latestOf(UUID endpointId) {
        return jdbc.query("SELECT " + LOG_COLUMNS + " FROM app_lm_webhook_delivery WHERE endpoint_id = ? "
                + "ORDER BY created_at DESC LIMIT 1", WebhookDeliveries::row, endpointId).stream().findFirst();
    }

    /** The same event, sent again as a new delivery with its own attempts; its event id is kept for deduping. */
    public boolean redeliver(UUID endpointId, UUID deliveryId, Instant at) {
        return jdbc.update("""
                INSERT INTO app_lm_webhook_delivery (workspace_id, endpoint_id, event_id, event_type, payload,
                                                     next_attempt_at, created_at)
                SELECT workspace_id, endpoint_id, event_id, event_type, payload, ?, ?
                  FROM app_lm_webhook_delivery WHERE id = ? AND endpoint_id = ? AND status IN ('DELIVERED', 'FAILED')""",
                Timestamp.from(at), Timestamp.from(at), deliveryId, endpointId) == 1;
    }

    public int purgeBefore(Instant before) {
        Integer purged = jdbc.queryForObject("SELECT app_lm_purge_old_webhook_deliveries(?)", Integer.class,
                Timestamp.from(before));
        return purged == null ? 0 : purged;
    }

    /** API keys' subscriptions whose key is revoked or expired (V288), across every workspace. */
    public int purgeLapsedSubscriptions(Instant at) {
        Integer purged = jdbc.queryForObject("SELECT app_lm_purge_lapsed_webhook_subscriptions(?)", Integer.class,
                Timestamp.from(at));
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
