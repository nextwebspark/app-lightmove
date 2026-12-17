package app.lightmove.api.platformwording.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** The release to serve instead of the live one, and why. */
public record PutWordingLiveRequest(
        @NotNull @Positive Integer version,
        @NotBlank @Size(max = 500) String reason
) {
}
