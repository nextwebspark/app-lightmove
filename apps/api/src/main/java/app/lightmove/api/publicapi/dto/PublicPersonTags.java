package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(name = "PersonTags", description = "The tags a person of the talent pool holds")
public record PublicPersonTags(
        @Schema(description = "The person's id, an executive's personId") UUID personId,
        @Schema(description = "The ids of the tags they hold") List<UUID> tagIds
) {}
