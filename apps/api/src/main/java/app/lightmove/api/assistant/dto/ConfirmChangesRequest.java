package app.lightmove.api.assistant.dto;

import app.lightmove.api.assistant.tool.TurnRecorder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The proposed changes the person ticked. Only changes the stored turn holds can be named. */
public record ConfirmChangesRequest(
        @NotEmpty(message = "Select at least one change")
        @Size(max = TurnRecorder.MAX_PROPOSED_CHANGES, message = "Too many changes in one request")
        List<@Valid ConfirmedChange> changes
) {}
