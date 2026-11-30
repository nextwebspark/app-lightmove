package app.lightmove.api.workspace.model;

import java.util.UUID;

/**
 * A firm founded its workspace. Published inside the founding transaction and the new workspace's scope, so what a
 * listener seeds for it (#1479: the privacy jurisdiction its company country implies) commits with it or not at all.
 * {@code companyCountry} is the picked company's, null for a firm typed in by hand.
 */
public record WorkspaceFounded(UUID workspaceId, UUID founderUserId, String companyCountry) {
}
