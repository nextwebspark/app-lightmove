package app.lightmove.api.migration.model;

import app.lightmove.api.migration.constant.BundleState;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A migration's bundle as a row lock reads it: where it is, and which upload it belongs to. */
public record HeldBundle(BundleState state, @Nullable UUID uploadId) {

    public boolean isUploading(UUID upload) {
        return state == BundleState.UPLOADING && upload.equals(uploadId);
    }
}
