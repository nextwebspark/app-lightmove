package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.constant.ApiValueEnum;
import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.publicapi.dto.PublicHandoff;
import app.lightmove.api.publicapi.service.HandoffLinks;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/** A link to the screen for what a key or an agent may not do, for whoever may read the position. */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class HandoffCapabilities {

    public static final String LINK = "handoffs.link";

    private final HandoffLinks links;

    @Capability(name = LINK, scope = ApiKeyScope.PROJECTS_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicHandoff link(CapabilityCaller caller, UUID projectId, String action, @Nullable UUID candidateId,
                              @Nullable UUID companyId) {
        return links.linkFor(caller.workspaceId(), projectId, ApiValueEnum.require(HandoffAction.class, action,
                "action"), candidateId, companyId);
    }
}
