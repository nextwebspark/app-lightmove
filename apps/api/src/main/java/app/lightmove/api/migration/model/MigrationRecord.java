package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.constant.MigratedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A migrated record's source id and the row it became (V262, F1). {@code importedAt} is the real time of the first load,
 * never the source's and never a later load's: retention counts a migrated person's period from it (F5), and loading a
 * record again is no contact. {@code lastLoadedAt} is the latest load.
 */
@Entity
@Table(name = "app_lm_migration_record")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MigrationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_system", nullable = false, updatable = false, length = 32)
    private SourceSystem sourceSystem;

    @Column(name = "source_entity", nullable = false, updatable = false, length = SourceRecordKey.MAX_ENTITY)
    private String sourceEntity;

    @Column(name = "source_id", nullable = false, updatable = false, length = SourceRecordKey.MAX_ID)
    private String sourceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_entity", nullable = false, updatable = false, length = 32)
    private MigratedEntity targetEntity;

    @Column(name = "target_id", nullable = false, updatable = false)
    private UUID targetId;

    @Column(name = "person_id", updatable = false)
    private UUID personId;

    @Column(name = "original_created_at")
    private Instant originalCreatedAt;

    @Column(name = "original_updated_at")
    private Instant originalUpdatedAt;

    @Column(name = "imported_at", nullable = false, updatable = false)
    private Instant importedAt;

    @Column(name = "last_loaded_at", nullable = false)
    private Instant lastLoadedAt;

    public static MigrationRecord of(UUID workspaceId, SourceRecordKey source, MigratedTarget target,
                                     SourceDates dates, Instant now) {
        MigrationRecord row = new MigrationRecord();
        row.workspaceId = workspaceId;
        row.sourceSystem = source.system();
        row.sourceEntity = source.entity();
        row.sourceId = source.id();
        row.targetEntity = target.entity();
        row.targetId = target.id();
        row.personId = target.personId();
        row.originalCreatedAt = dates.createdAt();
        row.originalUpdatedAt = dates.updatedAt();
        row.importedAt = now;
        row.lastLoadedAt = now;
        return row;
    }

    public boolean becameThe(MigratedTarget target) {
        return targetEntity == target.entity() && targetId.equals(target.id());
    }

    /** A delta run loads the record again: its source dates are the latest; when it was first imported stays. */
    public void reloaded(SourceDates dates, Instant now) {
        this.originalCreatedAt = dates.createdAt();
        this.originalUpdatedAt = dates.updatedAt();
        this.lastLoadedAt = now;
    }
}
