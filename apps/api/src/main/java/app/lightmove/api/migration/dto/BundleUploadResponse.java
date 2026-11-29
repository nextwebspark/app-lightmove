package app.lightmove.api.migration.dto;

import java.util.UUID;

/** How the file is to be sent, under this upload's id: this many parts of this size, numbered from 0, the last one at most the size. */
public record BundleUploadResponse(UUID uploadId, int partSizeBytes, int parts) {
}
