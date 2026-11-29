package app.lightmove.api.migration.repository;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The parts of an upload that have arrived (V265), by number. Sizes only; the bytes are in the document store. */
@Repository
@RequiredArgsConstructor
public class MigrationPartRepository {

    private final JdbcClient jdbc;

    /** A part sent again replaces the one before it: a retried request is never a second part. */
    public void record(UUID migrationId, int partNumber, int sizeBytes) {
        jdbc.sql("""
                        INSERT INTO app_lm_migration_part (migration_id, part_number, size_bytes)
                        VALUES (:migration, :part, :size)
                        ON CONFLICT (migration_id, part_number)
                        DO UPDATE SET size_bytes = EXCLUDED.size_bytes, stored_at = now()
                        """)
                .param("migration", migrationId)
                .param("part", partNumber)
                .param("size", sizeBytes)
                .update();
    }

    public List<Integer> sizesInOrder(UUID migrationId) {
        return jdbc.sql("SELECT part_number, size_bytes FROM app_lm_migration_part WHERE migration_id = :migration "
                        + "ORDER BY part_number")
                .param("migration", migrationId)
                .query((row, index) -> row.getInt("part_number") == index ? row.getInt("size_bytes") : -1)
                .list();
    }

    public void deleteAll(UUID migrationId) {
        jdbc.sql("DELETE FROM app_lm_migration_part WHERE migration_id = :migration")
                .param("migration", migrationId)
                .update();
    }
}
