package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** An executive's tasks: the open ones, soonest due first, then the latest done. */
@Schema(name = "Tasks")
public record PublicTasks(List<PublicTask> tasks) {}
