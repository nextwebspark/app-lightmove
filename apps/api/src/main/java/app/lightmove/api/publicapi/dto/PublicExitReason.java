package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

@Schema(name = "ExitReason", description = "A reason an executive left the process, sent as a status change's reasonId")
public record PublicExitReason(
        @Schema(description = "The reason's id") UUID id,
        @Schema(description = "Its name on screen", example = "Not open to a move") String label,
        @Schema(description = "Whether a status change giving it must carry a note") boolean requiresNote,
        @Schema(description = "Whether it is retired: still held, never given again") boolean retired,
        @Schema(description = "The keys of the statuses it may be given with") List<String> statuses
) {}
