package app.lightmove.api.webhook.service;

import app.lightmove.api.webhook.model.IntegrationEventQuery;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * The integration event log (V287): every webhook event as the envelope its deliveries send, whether or not an
 * endpoint hears it, read back by the public event feed and kept 30 days.
 */
@Service
@RequiredArgsConstructor
public class IntegrationEvents {

    private final JdbcTemplate jdbc;

    public void append(UUID eventId, UUID workspaceId, String eventType, UUID positionId, Instant occurredAt,
                       String payload) {
        jdbc.update("""
                INSERT INTO app_lm_integration_event (id, workspace_id, event_type, position_id, occurred_at, payload)
                VALUES (?, ?, ?, ?, ?, ?::jsonb)""",
                eventId, workspaceId, eventType, positionId, Timestamp.from(occurredAt), payload);
    }

    /** The envelopes matching the query, each as the JSON a delivery of it sends. Every value is bound. */
    public List<String> find(IntegrationEventQuery query) {
        if (query.types().isEmpty() || (query.positionIds() != null && query.positionIds().isEmpty())) {
            return List.of();
        }
        String direction = query.oldestFirst() ? "ASC" : "DESC";
        String sql = "SELECT payload::text FROM app_lm_integration_event WHERE workspace_id = ? "
                + "AND event_type = ANY (?)"
                + (query.positionIds() == null ? "" : " AND position_id = ANY (?)")
                + (query.since() == null ? "" : " AND occurred_at >= ?")
                + " ORDER BY occurred_at " + direction + ", id " + direction + " LIMIT ?";
        return jdbc.query(sql, statement -> {
            int index = 1;
            statement.setObject(index++, query.workspaceId());
            statement.setArray(index++, statement.getConnection().createArrayOf("varchar",
                    query.types().toArray(String[]::new)));
            if (query.positionIds() != null) {
                statement.setArray(index++, statement.getConnection().createArrayOf("uuid",
                        query.positionIds().toArray()));
            }
            if (query.since() != null) {
                statement.setTimestamp(index++, Timestamp.from(query.since()));
            }
            statement.setInt(index, query.limit());
        }, (rows, rowNumber) -> rows.getString(1));
    }

    /** The positions the workspace's log names: what a personal key's visibility is checked against. */
    public List<UUID> positionsOf(UUID workspaceId) {
        return jdbc.queryForList("SELECT DISTINCT position_id FROM app_lm_integration_event WHERE workspace_id = ?",
                UUID.class, workspaceId);
    }

    public int purgeBefore(Instant before) {
        Integer purged = jdbc.queryForObject("SELECT app_lm_purge_old_integration_events(?)", Integer.class,
                Timestamp.from(before));
        return purged == null ? 0 : purged;
    }
}
