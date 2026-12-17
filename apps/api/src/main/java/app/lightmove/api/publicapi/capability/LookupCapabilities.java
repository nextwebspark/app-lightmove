package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.publicapi.dto.PublicClients;
import app.lightmove.api.publicapi.dto.PublicMembers;
import app.lightmove.api.publicapi.dto.PublicStatuses;
import app.lightmove.api.publicapi.dto.PublicTeam;
import app.lightmove.api.publicapi.service.PublicLookupService;
import app.lightmove.api.publicapi.service.PublicReadService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * The values an integration's pickers offer instead of a pasted id. The workspace-wide ones are the firm's vocabulary
 * and staff, read under {@code PROJECT_BROWSE} as the screens' shared reference data is, which a workspace key may
 * read as itself; a position's team is that position's, under {@code WORK_VIEW}.
 */
@Capabilities
@RequiredArgsConstructor
public class LookupCapabilities {

    private final PublicLookupService lookups;
    private final PublicReadService reads;

    @Capability(name = "statuses.list", scope = ApiKeyScope.CANDIDATES_READ,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicStatuses statuses(CapabilityCaller caller) {
        return lookups.statuses(caller.workspaceId());
    }

    @Capability(name = "members.list", scope = ApiKeyScope.PROJECTS_READ,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicMembers members(CapabilityCaller caller) {
        return lookups.members(caller.workspaceId());
    }

    @Capability(name = "clients.list", scope = ApiKeyScope.PROJECTS_READ,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicClients clients(CapabilityCaller caller, @Nullable String nameContains) {
        return lookups.clients(caller.workspaceId(), nameContains);
    }

    @Capability(name = "projects.team", scope = ApiKeyScope.PROJECTS_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicTeam team(CapabilityCaller caller, UUID projectId) {
        return reads.team(CapabilityCallers.readerOf(caller), projectId);
    }
}
