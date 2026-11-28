package app.lightmove.api.core.capability;

import java.util.UUID;

/**
 * Whether a workspace lets writes in through a door outside the SPA; the assistant, whose every change its person
 * confirms in the SPA, always may. Off until an admin turns it on, so a workspace
 * that never asked for writes never takes one, whatever its members' keys carry.
 */
public interface ExternalWritePolicy {

    boolean allowsWrites(UUID workspaceId, CapabilitySurface surface);
}
