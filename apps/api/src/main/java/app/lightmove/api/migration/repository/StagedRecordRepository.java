package app.lightmove.api.migration.repository;

import app.lightmove.api.migration.model.StagedRecordDraft;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * A checked bundle's records, staged under the firm's workspace (V266, forced RLS): every call runs in a
 * {@code WorkspaceScope} on the migration's firm and names it.
 */
@Repository
@RequiredArgsConstructor
public class StagedRecordRepository {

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
}
