package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(name = "Client", description = "A live client or business unit record, as opening a position names it")
public record PublicClient(
        @Schema(description = "The record's id, sent as a new position's clientId") UUID id,
        @Schema(description = "Its name", example = "Group Finance") String name
) {}
