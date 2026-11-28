package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** An executive's new status on a position: every field a caller may set, and nothing else. */
@Schema(name = "StatusChange")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicStatusChange(
        @Schema(description = "A status key of the workspace's pipeline, such as contacted or interested",
                example = "contacted", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "A status is required")
        @Size(max = 40, message = "A status key is at most 40 characters")
        String status,
        @Schema(description = "Why they left the process, for a status that asks for a reason")
        UUID reasonId,
        @Schema(description = "A note on why, for a reason that asks for one", maxLength = 500)
        @Size(max = 500, message = "Keep the note to 500 characters")
        String note
) {}
