package app.lightmove.api.enrichment.contact.service;

import app.lightmove.api.candidate.service.CandidatePrivacySettingsService;
import app.lightmove.api.candidate.service.JurisdictionPolicy;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.enrichment.contact.constant.ContactLookupStanding;
import app.lightmove.api.enrichment.contact.dto.ContactLookupConfigResponse;
import app.lightmove.api.workspace.model.Workspace;
import app.lightmove.api.workspace.repository.WorkspaceRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Whether a workspace may look up a private email or phone (#1480, B13/B17): the admin's switch (V271), held off for a
 * jurisdiction on the deployment's list whatever it says, since the provider cannot say where each record came from.
 * Read on every lookup, so a change to the list or the switch takes effect at once.
 */
@Service
@RequiredArgsConstructor
public class ContactLookupSettingsService {

    private final ContactFinder finder;
    private final WorkspaceRepository workspaces;
    private final CandidatePrivacySettingsService privacySettings;
    private final JurisdictionPolicy jurisdictions;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ContactLookupConfigResponse configOf(UUID workspaceId) {
        return responseOf(require(workspaceId), isLocked(workspaceId));
    }

    @Transactional(readOnly = true)
    public ContactLookupStanding standingOf(UUID workspaceId) {
        if (isLocked(workspaceId)) {
            return ContactLookupStanding.LOCKED;
        }
        return require(workspaceId).isContactLookupEnabled() ? ContactLookupStanding.ALLOWED
                : ContactLookupStanding.TURNED_OFF;
    }

    /** Off is always allowed; on is refused while the jurisdiction holds lookup off. A no-op records nothing. */
    @Transactional
    public ContactLookupConfigResponse change(UUID actorId, UUID workspaceId, boolean enabled,
                                              HttpServletRequest httpRequest) {
        Workspace workspace = workspaces.lockById(workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
        boolean locked = isLocked(workspaceId);
        if (enabled && locked) {
            throw ApiException.of(ErrorCode.CONTACT_LOOKUP_LOCKED);
        }
        if (workspace.isContactLookupEnabled() != enabled) {
            workspace.changeContactLookup(enabled);
            audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                    .actor(actorId).workspace(workspaceId).from(httpRequest)
                    .detail("section", "contactLookup")
                    .detail("to", enabled ? "on" : "off")
                    .record();
        }
        return responseOf(workspace, locked);
    }

    /**
     * The jurisdiction is the firm's own declaration (#1479), so an admin who changes it moves this lock with it, as
     * with consent mode; the change is audited. Binding every UAE firm regardless needs a jurisdiction admins cannot
     * change, which is the open item 4 of epic #1467.
     */
    private boolean isLocked(UUID workspaceId) {
        return jurisdictions.blocksContactLookup(privacySettings.jurisdictionOf(workspaceId));
    }

    private Workspace require(UUID workspaceId) {
        return workspaces.findById(workspaceId).orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
    }

    private ContactLookupConfigResponse responseOf(Workspace workspace, boolean locked) {
        boolean offered = finder.isOffered();
        return new ContactLookupConfigResponse(offered, offered && workspace.isContactLookupEnabled() && !locked,
                locked);
    }
}
