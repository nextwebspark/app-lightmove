package app.lightmove.api.workspace.dto;

import jakarta.validation.constraints.NotNull;

/** Both doors, every time: a switch left out is never read as off. */
public record UpdateExternalWritesRequest(
        @NotNull(message = "Say whether API keys may change data") Boolean publicApi,
        @NotNull(message = "Say whether AI apps may change data") Boolean mcp
) {}
