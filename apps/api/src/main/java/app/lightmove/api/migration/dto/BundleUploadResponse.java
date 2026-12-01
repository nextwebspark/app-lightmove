package app.lightmove.api.migration.dto;

import java.util.UUID;

/** Parts are numbered from 0, and every one but the last is {@code partSizeBytes}. */
public record BundleUploadResponse(UUID uploadId, int partSizeBytes, int parts) {
}
