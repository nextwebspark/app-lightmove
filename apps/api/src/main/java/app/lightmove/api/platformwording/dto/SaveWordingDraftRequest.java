package app.lightmove.api.platformwording.dto;

import jakarta.validation.constraints.Size;

/** A text's new wording, or null to put the shipped text back when the drafts are published. */
public record SaveWordingDraftRequest(
        @Size(max = 4000) String text,
        @Size(max = 300) String note
) {
}
