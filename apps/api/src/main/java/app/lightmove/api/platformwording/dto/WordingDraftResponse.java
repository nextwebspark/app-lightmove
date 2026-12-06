package app.lightmove.api.platformwording.dto;

import java.time.Instant;

/**
 * A text's unpublished edit. {@code text} null: publishing puts the shipped text back. {@code outdated}: the shipped
 * text changed since it was saved, so it must be saved again before it can be published.
 */
public record WordingDraftResponse(
        String text,
        String note,
        String updatedBy,
        Instant updatedAt,
        boolean outdated
) {
}
