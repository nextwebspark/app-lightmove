package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Statuses", description = "The workspace's pipeline statuses in order, and the reasons for leaving it")
public record PublicStatuses(
        @Schema(description = "The statuses, in the pipeline's order") List<PublicStatus> statuses,
        @Schema(description = "The reasons, in the order the screens offer them") List<PublicExitReason> reasons
) {}
