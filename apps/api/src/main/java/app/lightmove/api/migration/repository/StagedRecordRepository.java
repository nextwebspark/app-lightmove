package app.lightmove.api.migration.repository;

import app.lightmove.api.migration.model.SourceValueCount;
import app.lightmove.api.migration.model.StagedRecordDraft;
import app.lightmove.api.migration.model.StagedTag;
import app.lightmove.api.migration.model.StagedUser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * A checked bundle's records, staged under the firm's workspace (V266, forced RLS): every call runs in a
 * {@code WorkspaceScope} on the migration's firm and names it.
 */
@Repository
@RequiredArgsConstructor
public class StagedRecordRepository {

    private static final RowMapper<SourceValueCount> COUNTED = (row, index) ->
            new SourceValueCount(row.getString("value"), row.getLong("count"));

    private final JdbcTemplate jdbc;

    public void insert(UUID workspaceId, UUID migrationId, List<StagedRecordDraft> records) {
        jdbc.batchUpdate("""
                        INSERT INTO app_lm_migration_staged_record (workspace_id, migration_id, entity, source_id, line,
                                                                    payload)
                        VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb))
                        """, records, records.size(), (statement, record) -> {
                    statement.setObject(1, workspaceId);
                    statement.setObject(2, migrationId);
                    statement.setString(3, record.entity());
                    statement.setString(4, record.sourceId());
                    statement.setLong(5, record.line());
                    statement.setString(6, record.payload());
                });
    }

    public int deleteAll(UUID workspaceId, UUID migrationId) {
        return jdbc.update("DELETE FROM app_lm_migration_staged_record WHERE workspace_id = ? AND migration_id = ?",
                workspaceId, migrationId);
    }

    public long count(UUID workspaceId, UUID migrationId) {
        Long count = jdbc.queryForObject("SELECT count(*) FROM app_lm_migration_staged_record "
                + "WHERE workspace_id = ? AND migration_id = ?", Long.class, workspaceId, migrationId);
        return count == null ? 0 : count;
    }

    /** Each candidacy's source status, or its stage where it has none, with how many candidacies hold it. */
    public List<SourceValueCount> candidacyStatuses(UUID workspaceId, UUID migrationId) {
        return jdbc.query("""
                SELECT value, count(*) AS count
                  FROM (SELECT coalesce(nullif(btrim(payload ->> 'status'), ''), btrim(payload ->> 'stage')) AS value
                          FROM app_lm_migration_staged_record
                         WHERE workspace_id = ? AND migration_id = ? AND entity = 'candidacy') candidacy
                 WHERE value <> ''
                 GROUP BY value ORDER BY count DESC, value""", COUNTED, workspaceId, migrationId);
    }

    public List<StagedUser> users(UUID workspaceId, UUID migrationId) {
        return jdbc.query("""
                SELECT source_id, payload ->> 'name' AS name, payload ->> 'email' AS email
                  FROM app_lm_migration_staged_record
                 WHERE workspace_id = ? AND migration_id = ? AND entity = 'user' AND btrim(source_id) <> ''
                 ORDER BY lower(payload ->> 'name'), source_id""",
                (row, index) -> new StagedUser(row.getString("source_id"), row.getString("name"),
                        row.getString("email")), workspaceId, migrationId);
    }

    /** How many records of an entity each source user is named on, by the field that names them. */
    public Map<String, Long> countsBy(UUID workspaceId, UUID migrationId, String entity, String field) {
        Map<String, Long> counts = new HashMap<>();
        jdbc.query("""
                SELECT payload ->> ? AS value, count(*) AS count FROM app_lm_migration_staged_record
                 WHERE workspace_id = ? AND migration_id = ? AND entity = ? AND payload ->> ? IS NOT NULL
                 GROUP BY 1""", (RowCallbackHandler) row -> counts.put(row.getString("value"), row.getLong("count")),
                field, workspaceId, migrationId, entity, field);
        return counts;
    }

    public List<StagedTag> tags(UUID workspaceId, UUID migrationId) {
        return jdbc.query("""
                SELECT source_id, payload ->> 'name' AS name FROM app_lm_migration_staged_record
                 WHERE workspace_id = ? AND migration_id = ? AND entity = 'tag' AND btrim(source_id) <> ''
                 ORDER BY lower(payload ->> 'name'), source_id""",
                (row, index) -> new StagedTag(row.getString("source_id"), row.getString("name")), workspaceId,
                migrationId);
    }

    /** How many people each source tag is given to. */
    public Map<String, Long> personTaggings(UUID workspaceId, UUID migrationId) {
        Map<String, Long> counts = new HashMap<>();
        jdbc.query("""
                SELECT payload ->> 'tag_id' AS value, count(*) AS count FROM app_lm_migration_staged_record
                 WHERE workspace_id = ? AND migration_id = ? AND entity = 'tagging'
                   AND payload ->> 'target_entity' = 'person'
                 GROUP BY 1""", (RowCallbackHandler) row -> counts.put(row.getString("value"), row.getLong("count")),
                workspaceId, migrationId);
        return counts;
    }

    /**
     * Each key people's {@code extra} holds, with how many people hold it. A blank key, or one longer than a mapping
     * keeps ({@code maxLength}), is left out: it still travels with its record.
     */
    public List<SourceValueCount> personExtraKeys(UUID workspaceId, UUID migrationId, int maxLength) {
        return jdbc.query("""
                SELECT key AS value, count(*) AS count
                  FROM app_lm_migration_staged_record, jsonb_object_keys(payload -> 'extra') AS key
                 WHERE workspace_id = ? AND migration_id = ? AND entity = 'person'
                   AND jsonb_typeof(payload -> 'extra') = 'object'
                   AND btrim(key) <> '' AND length(key) <= ?
                 GROUP BY key ORDER BY key""", COUNTED, workspaceId, migrationId, maxLength);
    }

    /** The first few distinct values, trimmed, people hold under each {@code extra} key: one pass for every key. */
    public Map<String, List<String>> personExtraSamples(UUID workspaceId, UUID migrationId, int perKey) {
        Map<String, List<String>> samples = new HashMap<>();
        jdbc.query("""
                SELECT key, value FROM (
                    SELECT key, value, row_number() OVER (PARTITION BY key ORDER BY value) AS rank
                      FROM (SELECT DISTINCT field.key, btrim(field.value) AS value
                              FROM app_lm_migration_staged_record,
                                   jsonb_each_text(payload -> 'extra') AS field
                             WHERE workspace_id = ? AND migration_id = ? AND entity = 'person'
                               AND jsonb_typeof(payload -> 'extra') = 'object'
                               AND btrim(field.value) <> '') AS distinct_values) AS ranked
                 WHERE rank <= ?""", (RowCallbackHandler) row -> samples
                .computeIfAbsent(row.getString("key"), ignored -> new ArrayList<>())
                .add(row.getString("value")), workspaceId, migrationId, perKey);
        return samples;
    }
}
