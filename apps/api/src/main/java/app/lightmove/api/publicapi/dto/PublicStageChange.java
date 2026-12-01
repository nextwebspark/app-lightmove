package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The Companies stage something moves to. */
@Schema(name = "StageChange")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicStageChange(
        @Schema(description = "The stage to move to", allowableValues = {"inUniverse", "shortlisted", "declined"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "A stage is required")
        @Pattern(regexp = "inUniverse|shortlisted|declined", message = "The stage is inUniverse, shortlisted or declined")
        String stage
) {}
