package app.lightmove.api.core.migration.service;

import java.util.UUID;

/**
 * Whom a migrated record may name as its author in a workspace: a member of it, current or past, or one of its own
 * former-colleague placeholders. {@code app_lm_user} is global and outside row-level security, so a mapping bug could
 * otherwise put another firm's person on this workspace's screens. Declared here and implemented by {@code migration},
 * so the features that file migrated records need not depend on it.
 */
public interface ImportedAuthors {

    /** @throws IllegalArgumentException for anyone else */
    void requireAuthorIn(UUID workspaceId, UUID authorId);
}
