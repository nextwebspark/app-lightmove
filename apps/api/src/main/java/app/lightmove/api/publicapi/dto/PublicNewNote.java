package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties(ignoreUnknown = false)
@Schema(name = "NewNote", description = "A note to add, in plain text")
public record PublicNewNote(
        @Schema(description = "What to write", example = "Open to a move in Q1; prefers Riyadh.")
        @NotBlank(message = "Write the note") @Size(max = MAX_BODY, message = "A note is at most 10,000 characters")
        String body,
        @Schema(description = "What it records; general when absent", nullable = true,
                allowableValues = {"general", "call", "meeting", "linkedin", "whatsapp"})
        @Pattern(regexp = "general|call|meeting|linkedin|whatsapp", message = "Not a kind of note this route adds")
        String kind,
        @Schema(description = "An executive's note only: true when it is about them on every position, not just "
                + "this one", nullable = true)
        Boolean forAllPositions
) {

    public static final int MAX_BODY = 10_000;

    public String kindOrGeneral() {
        return kind == null ? "general" : kind;
    }
}
