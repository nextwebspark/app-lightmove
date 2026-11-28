package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Notes", description = "A company's or an executive's notes, pinned first, then newest first")
public record PublicNotes(@Schema(description = "The notes") List<PublicNote> notes) {}
