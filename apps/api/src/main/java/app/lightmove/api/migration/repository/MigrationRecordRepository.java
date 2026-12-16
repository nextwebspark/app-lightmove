package app.lightmove.api.migration.repository;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.model.MigrationRecord;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MigrationRecordRepository extends JpaRepository<MigrationRecord, Long> {

    Optional<MigrationRecord> findByWorkspaceIdAndSourceSystemAndSourceEntityAndSourceId(
            UUID workspaceId, SourceSystem sourceSystem, String sourceEntity, String sourceId);
}
