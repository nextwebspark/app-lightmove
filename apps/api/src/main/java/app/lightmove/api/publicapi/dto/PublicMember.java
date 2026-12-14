package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(name = "Member", description = "A staff member of the workspace, as Uncava-On-Behalf-Of names them")
public record PublicMember(
        @Schema(description = "Their user id") UUID userId,
        @Schema(description = "Their name", example = "Sara Al-Mansour") String name,
        @Schema(description = "Their work email, to match them to the same person in another system") String email,
        @Schema(description = "Their job title", nullable = true, example = "Principal") String title
) {}
