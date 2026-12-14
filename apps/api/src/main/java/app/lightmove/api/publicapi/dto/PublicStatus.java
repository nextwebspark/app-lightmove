package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Status", description = "One status of the workspace's pipeline, as an executive's status names it")
public record PublicStatus(
        @Schema(description = "The key a status change sends", example = "contacted") String key,
        @Schema(description = "Its name on screen", example = "Contacted") String label,
        @Schema(description = "Whether it takes the executive out of the process, and so may ask for a reason")
        boolean outOfProcess,
        @Schema(description = "Whether it is retired: still held, never given again") boolean retired
) {}
