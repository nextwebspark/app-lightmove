package app.lightmove.api.migration.repository;

import app.lightmove.api.migration.constant.MappingKind;
import app.lightmove.api.migration.model.MigrationMapping;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** A migration's mapping (V267): a platform table, read and written from the console only. */
@Repository
@RequiredArgsConstructor
public class MigrationMappingRepository {

    private final JdbcClient jdbc;
    private final JdbcTemplate batch;

    public List<MigrationMapping> findAll(UUID migrationId) {
        return jdbc.sql("""
                        SELECT m.kind, m.source_key, m.target, m.target_detail, m.decided_at,
                               decider.full_name AS decided_by_name
                          FROM app_lm_migration_mapping m
                          LEFT JOIN app_lm_user decider ON decider.id = m.decided_by_user_id
                         WHERE m.migration_id = :migration""")
                .param("migration", migrationId)
                .query((row, index) -> {
                    Timestamp at = row.getTimestamp("decided_at");
                    return new MigrationMapping(MappingKind.valueOf(row.getString("kind")),
                            row.getString("source_key"), row.getString("target"), row.getString("target_detail"),
                            row.getString("decided_by_name"), at == null ? null : at.toInstant());
                })
                .list();
    }

    /**
     * Writes proposals in one batch. A proposal replaces another proposal, so it follows the firm's catalogue as it
     * changes (a colleague who has since joined, a tag since made), but never an operator's answer.
     */
    public void propose(UUID migrationId, List<MigrationMapping> proposals) {
        if (proposals.isEmpty()) {
            return;
        }
        batch.batchUpdate("""
                        INSERT INTO app_lm_migration_mapping (migration_id, kind, source_key, target, target_detail)
                        VALUES (?, ?, ?, ?, ?)
                        ON CONFLICT (migration_id, kind, source_key)
                        DO UPDATE SET target = EXCLUDED.target, target_detail = EXCLUDED.target_detail
                         WHERE app_lm_migration_mapping.decided_at IS NULL""", proposals, proposals.size(),
                (statement, proposal) -> {
                    statement.setObject(1, migrationId);
                    statement.setString(2, proposal.kind().name());
                    statement.setString(3, proposal.sourceKey());
                    statement.setString(4, proposal.target());
                    statement.setString(5, proposal.targetDetail());
                });
    }

    public void decide(UUID migrationId, MappingKind kind, String sourceKey, @Nullable String target,
                       @Nullable String targetDetail, UUID decidedBy) {
        jdbc.sql("""
                        INSERT INTO app_lm_migration_mapping
                            (migration_id, kind, source_key, target, target_detail, decided_by_user_id, decided_at)
                        VALUES (:migration, :kind, :key, :target, :detail, :by, now())
                        ON CONFLICT (migration_id, kind, source_key)
                        DO UPDATE SET target = EXCLUDED.target, target_detail = EXCLUDED.target_detail,
                                      decided_by_user_id = EXCLUDED.decided_by_user_id, decided_at = now()""")
                .param("migration", migrationId)
                .param("kind", kind.name())
                .param("key", sourceKey)
                .param("target", target)
                .param("detail", targetDetail)
                .param("by", decidedBy)
                .update();
    }
}
