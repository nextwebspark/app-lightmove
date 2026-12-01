package app.lightmove.api.publicapi.dto;

import app.lightmove.api.candidate.dto.PersonDocumentVersionResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** One file of a document, newest first: pass its id to the content route to download it. */
@Schema(name = "DocumentVersion")
public record PublicDocumentVersion(
        @Schema(description = "The file's id") UUID id,
        @Schema(description = "Its number among the document's files, from 1") int versionNo,
        @Schema(description = "Its file name", example = "Layla Haddad CV.pdf") String fileName,
        @Schema(description = "Its media type", example = "application/pdf") String contentType,
        @Schema(description = "Its size in bytes") long sizeBytes,
        @Schema(description = "When it was filed") Instant uploadedAt
) {

    public static PublicDocumentVersion of(PersonDocumentVersionResponse version) {
        return new PublicDocumentVersion(version.id(), version.versionNo(), version.fileName(), version.contentType(),
                version.sizeBytes(), version.uploadedAt());
    }
}
