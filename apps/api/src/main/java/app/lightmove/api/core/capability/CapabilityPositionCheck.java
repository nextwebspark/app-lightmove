package app.lightmove.api.core.capability;

import app.lightmove.api.core.security.rbac.ProjectAction;
import java.util.UUID;

/** How {@link CapabilityGate} checks a position, answered by the project module so core never reads its tables. */
public interface CapabilityPositionCheck {

    /** The workspace's position, or a 404 — never a hint that the id exists in another tenant. */
    void requireInWorkspace(UUID projectId, UUID workspaceId);

    /** The user's seat (or workspace-wide browse) holds the action on this position, re-read every call. */
    void requireAction(UUID userId, UUID workspaceId, UUID projectId, ProjectAction action);
}
