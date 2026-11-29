package app.lightmove.api.migration.dto;

import app.lightmove.api.core.migration.constant.SourceSystem;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** New migration: the firm's workspace, where its data comes from, and a label to tell its exports apart. */
public record CreateMigrationRequest(
        @NotNull UUID firmWorkspaceId,
        @NotNull SourceSystem source,
        @NotBlank @Size(max = 80) String label
) {
}
