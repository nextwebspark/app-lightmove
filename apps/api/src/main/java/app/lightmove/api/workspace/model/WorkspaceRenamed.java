package app.lightmove.api.workspace.model;

import java.util.UUID;

/** Signup's Back renamed the firm, inside the same transaction, so a seeded name still the old one can follow it. */
public record WorkspaceRenamed(UUID workspaceId, String previousName, String name) {
}
