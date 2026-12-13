package app.lightmove.api.workspace.model;

import java.util.UUID;

/**
 * A firm founded its workspace. Published inside the founding transaction and the new workspace's scope, so what a
 * listener seeds for it (the candidate privacy row: the firm's name and the founder as its privacy contact) commits with
 * it or not at all.
 */
public record WorkspaceFounded(UUID workspaceId, UUID founderUserId, String firmName, String founderEmail) {
}
