package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** A task marked done, or opened again. */
@Schema(name = "TaskStatusChange")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicTaskStatusChange(
        @Schema(description = "done or open", allowableValues = {"done", "open"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "A status is required")
        @Pattern(regexp = "done|open", message = "The status is done or open")
        String status
) {}
