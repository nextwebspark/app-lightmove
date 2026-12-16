package app.lightmove.api.project.service;

import app.lightmove.api.core.capability.CapabilityPositionCheck;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.project.repository.ProjectRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The capability gate's position checks: {@link ProjectAccess}'s ladder and the workspace's own projects. */
@Component
@RequiredArgsConstructor
class CapabilityPositionCheckAdapter implements CapabilityPositionCheck {

    private final ProjectRepository projects;
    private final ProjectAccess projectAccess;

    @Override
    public void requireInWorkspace(UUID projectId, UUID workspaceId) {
        projects.requireInWorkspace(projectId, workspaceId);
    }

    @Override
    public void requireAction(UUID userId, UUID workspaceId, UUID projectId, ProjectAction action) {
        projectAccess.requireAction(userId, workspaceId, projectId, action);
    }
}
