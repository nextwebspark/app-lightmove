package app.lightmove.api.migration.service;

import app.lightmove.api.migration.model.MigratedTarget;
import app.lightmove.api.migration.model.MigrationRecord;
import app.lightmove.api.migration.model.SourceDates;
import app.lightmove.api.migration.model.SourceRecordKey;
import app.lightmove.api.migration.repository.MigrationRecordRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The source-id map (F1): which row a migrated record became, so loading it again finds that row rather than writing a
 * second. Runs in the target workspace's scope, like every write a migration makes.
 */
@Service
@RequiredArgsConstructor
public class MigrationRecords {

    private final MigrationRecordRepository records;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Optional<MigrationRecord> find(UUID workspaceId, SourceRecordKey source) {
        return records.findByWorkspaceIdAndSourceSystemAndSourceEntityAndSourceId(workspaceId, source.system(),
                source.entity(), source.id());
    }

    /**
     * Remembers what a record became, in the transaction that wrote it, so the two commit or roll back together. The
     * same record loaded again keeps its row and takes the new dates; a record that became something else is a
     * loader's bug, refused rather than repointed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public MigrationRecord remember(UUID workspaceId, SourceRecordKey source, MigratedTarget target,
                                    SourceDates dates) {
        Optional<MigrationRecord> known = find(workspaceId, source);
        if (known.isPresent()) {
            MigrationRecord row = known.get();
            if (!row.becameThe(target)) {
                throw new IllegalStateException("Source record " + source.system() + " " + source.entity() + " "
                        + source.id() + " already became another " + row.getTargetEntity() + " row");
            }
            row.reloaded(dates, clock.instant());
            return row;
        }
        return records.save(MigrationRecord.of(workspaceId, source, target, dates, clock.instant()));
    }
}
