package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.publicapi.dto.PublicNewTask;
import app.lightmove.api.publicapi.dto.PublicTask;
import app.lightmove.api.publicapi.dto.PublicTaskStatusChange;
import app.lightmove.api.publicapi.dto.PublicTasks;
import app.lightmove.api.task.dto.CreateTaskRequest;
import app.lightmove.api.task.dto.TasksResponse;
import app.lightmove.api.task.dto.UpdateTaskRequest;
import app.lightmove.api.task.service.TaskService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * The tasks on a position's executives, through the service the screens use: an assignee must be on the position's
 * team, and only the task's own people (or whoever manages the team) may change it. A workspace key plans and reads
 * tasks; changing one is a person's, so it names a member with {@code Uncava-On-Behalf-Of}.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class TaskCapabilities {

    public static final String LIST = "tasks.list";
    public static final String CREATE = "tasks.create";
    public static final String CHANGE_STATUS = "tasks.change_status";

    private final TaskService tasks;

    @Capability(name = LIST, scope = ApiKeyScope.TASKS_READ, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicTasks list(CapabilityCaller caller, UUID projectId, UUID candidateId) {
        TasksResponse found = tasks.listOf(caller.actorUserId(), caller.workspaceId(), projectId, candidateId, false);
        return new PublicTasks(Stream.concat(found.open().stream(), found.done().stream()).map(PublicTask::of).toList());
    }

    @Capability(name = CREATE, scope = ApiKeyScope.TASKS_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public PublicTask create(CapabilityCaller caller, UUID projectId, UUID candidateId, PublicNewTask task,
                             @Nullable HttpServletRequest origin) {
        return PublicTask.of(tasks.create(caller.actorUserId(), caller.workspaceId(), projectId, candidateId,
                new CreateTaskRequest(task.title(), task.kind(), task.assigneeUserId(), task.dueAt(), task.detail(),
                        null, null), origin));
    }

    /** The task must be this position's: a route naming one position never changes another's task. */
    @Capability(name = CHANGE_STATUS, scope = ApiKeyScope.TASKS_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP})
    public PublicTask changeStatus(CapabilityCaller caller, UUID projectId, UUID taskId, PublicTaskStatusChange change,
                                   @Nullable HttpServletRequest origin) {
        if (!projectId.equals(tasks.projectOf(caller.workspaceId(), taskId))) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        // A task is its people's to change; a workspace key acting as itself has no place among them.
        if (caller.actsForWorkspace()) {
            throw ApiException.of(ErrorCode.API_KEY_ON_BEHALF_OF_REQUIRED);
        }
        return PublicTask.of(tasks.update(caller.actorUserId(), caller.workspaceId(), taskId,
                new UpdateTaskRequest(null, null, null, null, null, change.status()), origin));
    }
}
