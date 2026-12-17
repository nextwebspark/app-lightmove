package app.lightmove.api.webhook.service;

import app.lightmove.api.core.security.rbac.ProjectAccess;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.project.repository.ProjectRepository;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Whose events a key hears: a workspace key every position's, a person only those of the positions they work
 * ({@code WORK_EXECUTE}, re-read every call), so a seat held only as the client hears nothing.
 */
@Component
@RequiredArgsConstructor
public class IntegrationEventReach {

    private final ProjectAccess projectAccess;
    private final ProjectRepository projects;

    /** Of {@code positionIds}, those whose events {@code readerUserId} hears; every one when no person reads. */
    public Set<UUID> positionsHeardBy(@Nullable UUID readerUserId, UUID workspaceId, Collection<UUID> positionIds) {
        if (readerUserId == null) {
            return Set.copyOf(positionIds);
        }
        return projectAccess.projectsWithAction(readerUserId, workspaceId, positionIds, ProjectAction.WORK_EXECUTE);
    }

    /**
     * Whether a position of the workspace is one whose events the reader hears; false for one that is not there.
     * Never throws: it is asked inside the change an event is recorded for, about someone who may have left.
     */
    public boolean hears(@Nullable UUID readerUserId, UUID workspaceId, UUID positionId) {
        if (readerUserId == null) {
            return projects.findByIdAndWorkspaceId(positionId, workspaceId).isPresent();
        }
        return projectAccess.allows(readerUserId, workspaceId, positionId, ProjectAction.WORK_EXECUTE);
    }
}
