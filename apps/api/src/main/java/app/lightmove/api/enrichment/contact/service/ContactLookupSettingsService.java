package app.lightmove.api.enrichment.contact.service;

import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.enrichment.contact.dto.ContactLookupConfigResponse;
import app.lightmove.api.workspace.model.Workspace;
import app.lightmove.api.workspace.repository.WorkspaceRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Whether a workspace may look up a private email or phone (#1480): the admin's switch (V271), read on every lookup so
 * a change takes effect at once.
 */
@Service
@RequiredArgsConstructor
public class ContactLookupSettingsService {

    private final ContactFinder finder;
    private final WorkspaceRepository workspaces;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ContactLookupConfigResponse configOf(UUID workspaceId) {
        return responseOf(require(workspaceId));
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(UUID workspaceId) {
        return require(workspaceId).isContactLookupEnabled();
    }

    /** A no-op records nothing. */
    @Transactional
    public ContactLookupConfigResponse change(UUID actorId, UUID workspaceId, boolean enabled,
                                              HttpServletRequest httpRequest) {
        Workspace workspace = workspaces.lockById(workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
        if (workspace.isContactLookupEnabled() != enabled) {
            workspace.changeContactLookup(enabled);
            audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                    .actor(actorId).workspace(workspaceId).from(httpRequest)
                    .detail("section", "contactLookup")
                    .detail("to", enabled ? "on" : "off")
                    .record();
        }
        return responseOf(workspace);
    }

    private Workspace require(UUID workspaceId) {
        return workspaces.findById(workspaceId).orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
    }

    private ContactLookupConfigResponse responseOf(Workspace workspace) {
        boolean offered = finder.isOffered();
        return new ContactLookupConfigResponse(offered, offered && workspace.isContactLookupEnabled());
    }
}
