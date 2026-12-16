package app.lightmove.api.assistant.dto;

import app.lightmove.api.assistant.tool.TurnRecorder;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * One proposed change the person confirms, by its place in the turn's list: a status change may carry the reason and
 * note its way out asks for, which the person adds here, never the model.
 */
public record ConfirmedChange(
        @NotNull(message = "Name the change by its index") @Min(0) @Max(TurnRecorder.MAX_PROPOSED_CHANGES - 1) Integer index,
        UUID reasonId,
        @Size(max = 500, message = "Keep the note to 500 characters") String note
) {}
