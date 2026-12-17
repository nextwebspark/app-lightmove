package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Clients", description = "The workspace's live client or business unit records, by name")
public record PublicClients(@Schema(description = "The records") List<PublicClient> clients) {}
