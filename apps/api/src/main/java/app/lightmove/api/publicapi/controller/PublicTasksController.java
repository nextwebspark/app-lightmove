package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.TaskCapabilities;
import app.lightmove.api.publicapi.dto.PublicNewTask;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.service.PublicApiReadAudit;
import app.lightmove.api.publicapi.dto.PublicTask;
import app.lightmove.api.publicapi.dto.PublicTaskStatusChange;
import app.lightmove.api.publicapi.dto.PublicTasks;
import app.lightmove.api.publicapi.service.PublicIdempotency;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** The tasks on a position's executives: thin over {@link TaskCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public/projects", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Tasks", description = "What is due on a position's executives, and for whom")
@ApiResponse(responseCode = "400", description = "A field is missing, out of range or not one of its values "
        + "(VALIDATION_FAILED), the assignee is not on the position's team (TASK_ASSIGNEE_NOT_ON_TEAM), or the body "
        + "names a field this route does not take",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks the scope (API_KEY_SCOPE_MISSING), the workspace "
        + "does not allow changes through keys (EXTERNAL_WRITES_DISABLED), or the caller may not work the position "
        + "or change the task (FORBIDDEN, TASK_NOT_YOURS)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position, executive or task in the key's workspace "
        + "(NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicTasksController {

    private final TaskCapabilities tasks;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;
    private final PublicIdempotency idempotency;

    @GetMapping("/{projectId}/candidates/{candidateId}/tasks")
    @Operation(operationId = "listTasks", summary = "List an executive's tasks",
            description = "Needs `tasks:read`. The open tasks, soonest due first, then the latest done.")
    @ApiResponse(responseCode = "200", description = "The executive's tasks")
    public PublicTasks list(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                            @Parameter(description = "The position's id") @PathVariable UUID projectId,
                            @Parameter(description = "The executive's id within the position")
                            @PathVariable UUID candidateId,
                            HttpServletRequest request) {
        PublicTasks found = tasks.list(callers.of(key, request), projectId, candidateId);
        audit.record(key, projectId, request, found.tasks().size());
        return found;
    }

    @PostMapping(path = "/{projectId}/candidates/{candidateId}/tasks", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "createTask", summary = "Plan a task on an executive",
            description = "Needs `tasks:write`. For someone on the position's team, due when you say; they are "
                    + "told, as when it is planned on screen. Send an `Idempotency-Key` so a retry plans nothing twice.")
    @ApiResponse(responseCode = "201", description = "The task as planned",
            headers = @Header(name = PublicWritesController.REPLAYED,
                    description = "true when answered from an earlier request's key"))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> create(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The executive's id within the position") @PathVariable UUID candidateId,
            @Parameter(description = "1 to 255 printable characters naming this create, such as a UUID")
            @RequestHeader(name = PublicWritesController.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody PublicNewTask task,
            HttpServletRequest request) {
        PublicIdempotency.Answer answer = idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + request.getRequestURI(), task, HttpStatus.CREATED.value(),
                () -> tasks.create(callers.of(key, request), projectId, candidateId, task, request));
        return ResponseEntity.status(answer.status())
                .header(PublicWritesController.REPLAYED, String.valueOf(answer.replayed()))
                .body(answer.body());
    }

    @PutMapping(path = "/{projectId}/tasks/{taskId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "changeTaskStatus", summary = "Mark a task done, or open it again",
            description = "Needs `tasks:write`. The task's own people, or whoever manages the position's team, may "
                    + "change it. A workspace key names who it acts for with `Uncava-On-Behalf-Of`.")
    @ApiResponse(responseCode = "200", description = "The task as it now stands")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public PublicTask changeStatus(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                   @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                   @Parameter(description = "The task's id") @PathVariable UUID taskId,
                                   @RequestBody PublicTaskStatusChange change,
                                   HttpServletRequest request) {
        return tasks.changeStatus(callers.of(key, request), projectId, taskId, change, request);
    }
}
