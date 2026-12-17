package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.publicapi.dto.PublicEvents;
import app.lightmove.api.publicapi.service.PublicEventService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * The event feed, for a tool that polls rather than takes webhooks. Workspace-wide like the lookups, so a workspace
 * key reads it as itself; which positions a person hears is the service's, per event, on {@code WORK_EXECUTE}.
 */
@Capabilities
@RequiredArgsConstructor
public class EventCapabilities {

    private final PublicEventService events;

    @Capability(name = "events.list", scope = ApiKeyScope.PROJECTS_READ,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicEvents list(CapabilityCaller caller, @Nullable List<String> types, @Nullable UUID positionId,
                             @Nullable Instant since, @Nullable String order, @Nullable Integer limit) {
        return events.list(CapabilityCallers.readerOf(caller), types, positionId, since, order, limit);
    }
}
