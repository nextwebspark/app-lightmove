package app.lightmove.api.publicapi.service;

import app.lightmove.api.core.security.apikey.PublicReader;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.project.service.ProjectAccess;
import app.lightmove.api.project.service.ProjectLookup;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Component;

/**
 * Whether a reader may read a position: a personal key or connection where its user holds {@code WORK_VIEW}, re-read
 * every call as {@code ProjectAccess} does; a workspace key every position of its own workspace and none of another's.
 * The MCP tools ask it first so a refusal names the position rather than a row; {@code CapabilityGate} asks the same
 * again for the capability itself.
 */
@Component
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class PublicApiAuthorizer {

    private final ProjectAccess projectAccess;
    private final ProjectLookup projects;

    /** The position alone, for a reader whose scopes were already checked. */
    public void requireProjectRead(PublicReader reader, UUID projectId) {
        if (reader.readsWholeWorkspace()) {
            projects.requireInWorkspace(projectId, reader.workspaceId());
        } else {
            projectAccess.requireAction(reader.userId(), reader.workspaceId(), projectId, ProjectAction.WORK_VIEW);
        }
    }
}
