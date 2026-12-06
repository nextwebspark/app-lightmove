package app.lightmove.api.platformwording.model;

import java.time.Instant;

/** One saved, unpublished edit. A null {@code text} puts the shipped text back; {@code updatedBy} is a name. */
public record WordingDraft(
        String key,
        String text,
        String shippedSha256,
        String note,
        String updatedBy,
        Instant updatedAt
) {
}
