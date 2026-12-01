package app.lightmove.api.publicapi.dto;

import app.lightmove.api.core.validation.PlausibleDate;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A position to open: its title, and its client, either one the workspace holds or a new one named here, never both.
 * Whoever opens it becomes its lead, as on screen.
 */
@Schema(name = "NewProject")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicNewProject(
        @Schema(description = "The role's title", example = "Group CFO", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "Enter the position title")
        @Size(max = 160, message = "That title is too long")
        String title,
        @Schema(description = "A client the workspace holds: a position's clientId")
        UUID clientId,
        @Schema(description = "A new client to make with the position, by name, when clientId is not given")
        @Size(max = 160, message = "That name is too long")
        String newClientName,
        @Schema(description = "search (the default) or mapping", allowableValues = {"search", "mapping"})
        @Pattern(regexp = "search|mapping", message = "The type is search or mapping")
        String type,
        @Schema(description = "When the hire is wanted by")
        @PlausibleDate
        LocalDate targetDate
) {}
