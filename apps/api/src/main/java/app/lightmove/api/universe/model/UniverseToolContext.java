package app.lightmove.api.universe.model;

import app.lightmove.api.core.capability.CapabilitySurface;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import java.util.Objects;
import java.util.UUID;

/** Whom a universe operation runs for, set by the door that authorised the position, never by a model. */
public final class UniverseToolContext {

    private final UUID workspaceId;
    private final UUID projectId;
    private final UUID actingUserId;
    private final CapabilitySurface caller;

    private UniverseToolContext(UUID workspaceId, UUID projectId, UUID actingUserId, CapabilitySurface caller) {
        this.workspaceId = Objects.requireNonNull(workspaceId, "workspaceId");
        this.projectId = Objects.requireNonNull(projectId, "projectId");
        this.actingUserId = Objects.requireNonNull(actingUserId, "actingUserId");
        this.caller = Objects.requireNonNull(caller, "caller");
    }

    /** An assistant ask, gated {@code WORK_EXECUTE} on the position once, at its endpoint. */
    public static UniverseToolContext forAssistantAsk(UUID actingUserId, UUID workspaceId, UUID projectId) {
        return new UniverseToolContext(workspaceId, projectId, actingUserId, CapabilitySurface.ASSISTANT);
    }

    public UUID workspaceId() {
        return workspaceId;
    }

    public UUID projectId() {
        return projectId;
    }

    public UUID actingUserId() {
        return actingUserId;
    }

    public CapabilitySurface caller() {
        return caller;
    }

    /** Every door so far works the position ({@code WORK_EXECUTE}), so an operation reads as staff. */
    public ProjectAudience audience() {
        return ProjectAudience.STAFF;
    }
}
