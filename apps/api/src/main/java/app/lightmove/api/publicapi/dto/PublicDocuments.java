package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** The documents on an executive. */
@Schema(name = "Documents")
public record PublicDocuments(List<PublicDocument> documents) {}
