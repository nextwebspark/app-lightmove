package app.lightmove.api.workspace.service;

import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.capability.CapabilitySurface;
import app.lightmove.api.core.capability.ExternalWritePolicy;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.workspace.dto.ExternalWritesResponse;
import app.lightmove.api.workspace.dto.UpdateExternalWritesRequest;
import app.lightmove.api.workspace.model.Workspace;
import app.lightmove.api.workspace.repository.WorkspaceRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The admin's say over writes from outside the SPA (V249), read by the capability gate on every write. */
@Service
@RequiredArgsConstructor
public class ExternalWriteSettingsService implements ExternalWritePolicy {

    private final WorkspaceRepository workspaces;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ExternalWritesResponse get(UUID workspaceId) {
        return responseOf(require(workspaceId));
    }

    /** A no-op change records nothing. */
    @Transactional
    public ExternalWritesResponse change(UUID actorId, UUID workspaceId, UpdateExternalWritesRequest request,
                                         HttpServletRequest httpRequest) {
        Workspace workspace = workspaces.lockById(workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
        ExternalWritesResponse before = responseOf(workspace);
        ExternalWritesResponse after = new ExternalWritesResponse(request.publicApi(), request.mcp());
        if (before.equals(after)) {
            return before;
        }
        workspace.changeExternalWrites(after.publicApi(), after.mcp());
        audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                .actor(actorId).workspace(workspaceId).from(httpRequest)
                .detail("section", "externalWrites")
                .detailIfPresent("publicApi", switched(before.publicApi(), after.publicApi()))
                .detailIfPresent("mcp", switched(before.mcp(), after.mcp()))
                .record();
        return after;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean allowsWrites(UUID workspaceId, CapabilitySurface surface) {
        Workspace workspace = require(workspaceId);
        return switch (surface) {
            case PUBLIC_API -> workspace.isPublicApiWritesAllowed();
            case MCP -> workspace.isMcpWritesAllowed();
            // Not a door from outside: the person confirms each change in the SPA, as if they had made it there.
            case ASSISTANT -> true;
        };
    }

    private Workspace require(UUID workspaceId) {
        return workspaces.findById(workspaceId).orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
    }

    private static ExternalWritesResponse responseOf(Workspace workspace) {
        return new ExternalWritesResponse(workspace.isPublicApiWritesAllowed(), workspace.isMcpWritesAllowed());
    }

    private static String switched(boolean before, boolean after) {
        return before == after ? null : after ? "on" : "off";
    }
}
