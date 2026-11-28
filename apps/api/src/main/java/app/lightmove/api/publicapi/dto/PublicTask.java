package app.lightmove.api.publicapi.dto;

import app.lightmove.api.task.dto.TaskPersonDto;
import app.lightmove.api.task.dto.TaskResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** One task on an executive: what is due, by when, for whom. Never the note it came from. */
@Schema(name = "Task")
public record PublicTask(
        @Schema(description = "The task's id") UUID id,
        @Schema(description = "The executive it is about, within the position") UUID candidateId,
        @Schema(description = "What is to be done", example = "Call about the board role") String title,
        @Schema(description = "call, email, meeting, follow_up or todo") String kind,
        @Schema(description = "More about it", nullable = true) String detail,
        @Schema(description = "When it is due") Instant dueAt,
        @Schema(description = "open, done or cancelled") String status,
        @Schema(description = "Whose task it is: a staff member's user id") UUID assigneeUserId,
        @Schema(description = "Their name") String assigneeName,
        @Schema(description = "When it was done", nullable = true) Instant completedAt,
        @Schema(description = "When it was planned") Instant createdAt
) {

    public static PublicTask of(TaskResponse task) {
        TaskPersonDto assignee = task.assignee();
        return new PublicTask(task.id(), task.candidateId(), task.title(), task.kind(), task.detail(), task.dueAt(),
                task.status(), assignee == null ? null : assignee.userId(), assignee == null ? null : assignee.fullName(),
                task.completedAt(), task.createdAt());
    }
}
