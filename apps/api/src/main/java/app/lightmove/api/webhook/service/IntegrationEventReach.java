package app.lightmove.api.webhook.service;

import app.lightmove.api.core.security.rbac.ProjectAccess;
import app.lightmove.api.core.security.rbac.ProjectAction;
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

    /** Of {@code positionIds}, those whose events {@code readerUserId} hears; every one when no person reads. */
    public Set<UUID> positionsHeardBy(@Nullable UUID readerUserId, UUID workspaceId, Collection<UUID> positionIds) {
        if (readerUserId == null) {
            return Set.copyOf(positionIds);
        }
        return projectAccess.projectsWithAction(readerUserId, workspaceId, positionIds, ProjectAction.WORK_EXECUTE);
    }
}
