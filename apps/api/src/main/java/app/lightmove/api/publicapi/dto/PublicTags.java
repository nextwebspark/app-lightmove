package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Tags", description = "The workspace's tags, by name")
public record PublicTags(@Schema(description = "The tags") List<PublicTag> tags) {}
