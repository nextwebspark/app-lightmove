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
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.project.constant.ProjectType;
import app.lightmove.api.project.dto.CreateProjectRequest;
import app.lightmove.api.project.dto.NewClientRequest;
import app.lightmove.api.project.dto.ProjectResponse;
import app.lightmove.api.project.dto.UpdateProjectRequest;
import app.lightmove.api.project.service.ProjectService;
import app.lightmove.api.publicapi.dto.PublicNewProject;
import app.lightmove.api.publicapi.dto.PublicProject;
import app.lightmove.api.publicapi.dto.PublicTargetDate;
import app.lightmove.api.publicapi.service.PublicReadService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * Positions themselves, through the service the screens use: whoever opens one becomes its lead, and its client is
 * one the workspace holds or one made with it. A workspace key opens one only for a member, who then leads it.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class ProjectCapabilities {

    public static final String CREATE = "projects.create";
    public static final String SET_TARGET_DATE = "projects.set_target_date";

    private final ProjectService projects;
    private final PublicReadService reads;

    @Capability(name = CREATE, scope = ApiKeyScope.PROJECTS_WRITE, workspaceAction = WorkspaceAction.PROJECT_CREATE,
            risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public PublicProject create(CapabilityCaller caller, PublicNewProject project, @Nullable HttpServletRequest origin) {
        if ((project.clientId() == null) == (project.newClientName() == null || project.newClientName().isBlank())) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "clientId",
                    "Name a client the workspace holds, or a new one, but not both");
        }
        NewClientRequest newClient = project.clientId() != null ? null
                : new NewClientRequest(null, project.newClientName().strip(), null);
        ProjectType type = project.type() == null ? null : ProjectType.valueOf(project.type().toUpperCase(Locale.ROOT));
        ProjectResponse created = projects.create(caller.actorUserId(), caller.workspaceId(),
                new CreateProjectRequest(project.clientId(), newClient, project.title().strip(), project.targetDate(),
                        type, null, null, null), origin);
        return reads.project(CapabilityCallers.readerOf(caller), created.id());
    }

    @Capability(name = SET_TARGET_DATE, scope = ApiKeyScope.PROJECTS_WRITE, action = ProjectAction.PROJECT_EDIT,
            risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP})
    public PublicProject setTargetDate(CapabilityCaller caller, UUID projectId, PublicTargetDate change,
                                       @Nullable HttpServletRequest origin) {
        projects.update(caller.actorUserId(), caller.workspaceId(), projectId,
                new UpdateProjectRequest(change.targetDate()), origin);
        return reads.project(CapabilityCallers.readerOf(caller), projectId);
    }
}
