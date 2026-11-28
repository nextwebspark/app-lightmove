package app.lightmove.api.publicapi.dto;

import app.lightmove.api.candidate.dto.PersonDocumentResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A document on an executive, with its files, newest first. The person's, so the same on every position. */
@Schema(name = "Document")
public record PublicDocument(
        @Schema(description = "The document's id") UUID id,
        @Schema(description = "cv, cover_letter, reference, certificate, assessment or other") String category,
        @Schema(description = "Its title", example = "Layla Haddad CV") String title,
        @Schema(description = "Whether it is the person's main CV") boolean primaryCv,
        @Schema(description = "When it was first filed") Instant createdAt,
        @Schema(description = "When it last changed") Instant updatedAt,
        @Schema(description = "Its files, newest first") List<PublicDocumentVersion> versions
) {

    public static PublicDocument of(PersonDocumentResponse document) {
        return new PublicDocument(document.id(), document.category(), document.title(), document.primaryCv(),
                document.createdAt(), document.updatedAt(),
                document.versions().stream().map(PublicDocumentVersion::of).toList());
    }
}
