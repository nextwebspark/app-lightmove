package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What an upload became: a new document, or the next file of one already on the person, named like it. */
@Schema(name = "DocumentFiled")
public record PublicDocumentFiled(
        @Schema(description = "created or new_version") String outcome,
        PublicDocument document
) {}
