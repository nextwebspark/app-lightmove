package app.lightmove.api.publicapi.dto;

import app.lightmove.api.candidate.dto.CandidateTagResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(name = "Tag", description = "One of the workspace's tags for its talent pool")
public record PublicTag(
        @Schema(description = "The tag's id") UUID id,
        @Schema(description = "Its name", example = "Open to relocate") String label,
        @Schema(description = "Whether it is retired: still held, never given again") boolean retired
) {

    public static PublicTag of(CandidateTagResponse tag) {
        return new PublicTag(tag.id(), tag.label(), tag.retired());
    }
}
