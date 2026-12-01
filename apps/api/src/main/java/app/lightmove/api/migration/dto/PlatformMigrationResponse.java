package app.lightmove.api.migration.dto;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.constant.BundleState;
import app.lightmove.api.migration.model.BundleReport;
import app.lightmove.api.migration.model.Migration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One migration, as the console's list and its page draw it. The report's problems name places, never values. */
public record PlatformMigrationResponse(
        UUID id,
        String ref,
        UUID firmWorkspaceId,
        String firmName,
        @Nullable UUID sandboxWorkspaceId,
        @Nullable String sandboxName,
        SourceSystem source,
        String label,
        @Nullable String createdByName,
        Instant createdAt,
        BundleState bundleState,
        @Nullable String bundleFileName,
        @Nullable Long bundleSizeBytes,
        @Nullable String uploadedByName,
        @Nullable Instant uploadedAt,
        @Nullable Instant checkedAt,
        @Nullable BundleReport report,
        @Nullable String lastStepByName,
        Instant lastStepAt
) {

    /** For the list: the report's counts, without the problems themselves. */
    public static PlatformMigrationResponse summaryOf(Migration migration) {
        BundleReport report = migration.report();
        return of(migration, report == null ? null
                : new BundleReport(report.source(), report.recordCounts(), List.of(), report.problemCount()));
    }

    public static PlatformMigrationResponse of(Migration migration) {
        return of(migration, migration.report());
    }

    private static PlatformMigrationResponse of(Migration migration, @Nullable BundleReport report) {
        return new PlatformMigrationResponse(migration.id(), migration.ref(), migration.firmWorkspaceId(),
                migration.firmName(), migration.sandboxWorkspaceId(), migration.sandboxName(), migration.source(),
                migration.label(), migration.createdByName(), migration.createdAt(), migration.bundleState(),
                migration.bundleFileName(), migration.bundleSizeBytes(), migration.uploadedByName(),
                migration.uploadedAt(), migration.checkedAt(), report, migration.lastStepByName(),
                migration.lastStepAt());
    }
}
