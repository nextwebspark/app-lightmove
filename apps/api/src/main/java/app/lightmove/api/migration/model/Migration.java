package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.constant.BundleState;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A firm's data migration (V266), with the names the console shows beside its ids. A name is null once its person is
 * erased; the sandbox's is null once it is gone.
 */
public record Migration(
        UUID id,
        int refNumber,
        UUID firmWorkspaceId,
        String firmName,
        @Nullable UUID sandboxWorkspaceId,
        @Nullable String sandboxName,
        UUID serviceUserId,
        SourceSystem source,
        String label,
        @Nullable String createdByName,
        Instant createdAt,
        BundleState bundleState,
        @Nullable UUID bundleUploadId,
        @Nullable String bundleFileName,
        @Nullable Long bundleSizeBytes,
        @Nullable String bundleSha256,
        @Nullable UUID uploadedByUserId,
        @Nullable String uploadedByName,
        @Nullable Instant uploadedAt,
        @Nullable Instant checkedAt,
        @Nullable BundleReport report,
        @Nullable String lastStepByName,
        Instant lastStepAt
) {

    /** What the console and the firm's audit log call it: M-0012. */
    public String ref() {
        return refOf(refNumber);
    }

    public static String refOf(int refNumber) {
        return "M-%04d".formatted(refNumber);
    }

    /** Where every upload's parts are stored: under the firm's documents, so the firm's purge takes them. */
    public String bundlePrefix() {
        return "ws/" + firmWorkspaceId + "/migrations/" + id + "/bundle/";
    }

    /** Every part of one upload. */
    public String uploadPrefix(UUID uploadId) {
        return bundlePrefix() + uploadId + "/";
    }

    public String partKey(UUID uploadId, int partNumber) {
        return uploadPrefix(uploadId) + "%06d".formatted(partNumber);
    }
}
