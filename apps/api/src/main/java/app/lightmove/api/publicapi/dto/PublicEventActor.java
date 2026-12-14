package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(name = "EventActor", description = "Who made the change, and through which door")
public record PublicEventActor(
        @Schema(description = "USER, SERVICE (a workspace key's own account) or SYSTEM (an automation)",
                example = "USER") String kind,
        @Schema(description = "The user's or service account's id; null for SYSTEM", nullable = true) UUID id,
        @Schema(description = "UNCAVA for the app itself, else API_KEY_PERSONAL, API_KEY_SERVICE, MCP_OAUTH, "
                + "MCP_API_KEY or ASSISTANT", example = "UNCAVA") String via
) {}
