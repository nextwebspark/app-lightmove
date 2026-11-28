package app.lightmove.api.publicapi.dto;

import app.lightmove.api.task.model.Task;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** A task to plan on an executive: every field a caller may set, and nothing else. */
@Schema(name = "NewTask")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicNewTask(
        @Schema(description = "What is to be done, on one line", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "A title is required")
        @Size(max = Task.MAX_TITLE, message = "A title is at most 200 characters")
        @Pattern(regexp = Task.ONE_LINE, message = Task.ONE_LINE_ONLY)
        String title,
        @Schema(description = "call, email, meeting, follow_up or todo", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "A kind is required")
        @Pattern(regexp = "call|email|meeting|follow_up|todo",
                message = "The kind is call, email, meeting, follow_up or todo")
        String kind,
        @Schema(description = "Whose task it is: a user id of someone on the position's team",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "Name who the task is for")
        UUID assigneeUserId,
        @Schema(description = "When it is due", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "A due time is required")
        Instant dueAt,
        @Schema(description = "More about it", maxLength = Task.MAX_DETAIL)
        @Size(max = Task.MAX_DETAIL, message = "Keep the detail to 500 characters")
        String detail
) {}
