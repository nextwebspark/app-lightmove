package app.lightmove.api.migration.repository;

import app.lightmove.api.migration.model.StoredPart;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The parts of an upload that have arrived (V266), by number. The bytes are in the document store. */
@Repository
@RequiredArgsConstructor
public class MigrationPartRepository {

    private final JdbcClient jdbc;

    /** A part sent again replaces the one before it. Answers the key it replaced, whose bytes are no longer read. */
    public Optional<String> record(UUID migrationId, StoredPart part) {
        Optional<String> replaced = jdbc.sql("""
                        SELECT storage_key FROM app_lm_migration_part
                         WHERE migration_id = :migration AND part_number = :part""")
                .param("migration", migrationId)
                .param("part", part.partNumber())
                .query(String.class)
                .optional();
        jdbc.sql("""
                        INSERT INTO app_lm_migration_part (migration_id, part_number, size_bytes, storage_key)
                        VALUES (:migration, :part, :size, :key)
                        ON CONFLICT (migration_id, part_number)
                        DO UPDATE SET size_bytes = EXCLUDED.size_bytes, storage_key = EXCLUDED.storage_key,
                                      stored_at = now()
                        """)
                .param("migration", migrationId)
                .param("part", part.partNumber())
                .param("size", part.sizeBytes())
                .param("key", part.storageKey())
                .update();
        return replaced;
    }

    public List<StoredPart> inOrder(UUID migrationId) {
        return jdbc.sql("""
                        SELECT part_number, size_bytes, storage_key FROM app_lm_migration_part
                         WHERE migration_id = :migration ORDER BY part_number""")
                .param("migration", migrationId)
                .query((row, index) -> new StoredPart(row.getInt("part_number"), row.getInt("size_bytes"),
                        row.getString("storage_key")))
                .list();
    }

    public void deleteAll(UUID migrationId) {
        jdbc.sql("DELETE FROM app_lm_migration_part WHERE migration_id = :migration")
                .param("migration", migrationId)
                .update();
    }
}
