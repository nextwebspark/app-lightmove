package app.lightmove.api.platformwording.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** What a release changes and why, recorded with it. */
public record PublishWordingRequest(@NotBlank @Size(max = 500) String note) {
}
