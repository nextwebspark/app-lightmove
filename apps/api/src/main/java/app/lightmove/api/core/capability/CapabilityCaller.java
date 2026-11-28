package app.lightmove.api.core.capability;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.tenant.TenantPrincipal;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Whoever calls a capability, whichever door they came through: the workspace every read and write is scoped to, the
 * account every change is attributed to, and the scopes that are its ceiling. A person's account is also bounded by
 * their live permissions; a workspace key's service account ({@link #actsForWorkspace}) by its scopes alone.
 */
public record CapabilityCaller(
        UUID workspaceId,
        /** The person, or the workspace key's service account: what every created_by and activity line names. */
        UUID actorUserId,
        /** A workspace key acting as itself: every position of its workspace, no person's permissions over it. */
        boolean actsForWorkspace,
        CallerVia via,
        /** The key, or the OAuth grant behind a token. */
        UUID credentialId,
        /** The OAuth client's id; none for a key. */
        @Nullable String clientId,
        Set<ApiKeyScope> scopes,
        /** The member a workspace key asked to act for; the gate checks it and narrows the call to them. */
        @Nullable UUID onBehalfOf,
        @Nullable String ipAddress,
        @Nullable String userAgent
) implements TenantPrincipal {

    public CapabilityCaller {
        scopes = Set.copyOf(scopes);
    }

    public boolean holds(ApiKeyScope scope) {
        return scopes.contains(scope);
    }

    /**
     * The call as that member makes it: their permissions bound it and their name is on the change, while the key
     * stays the credential the audit line names.
     */
    public CapabilityCaller actingFor(UUID memberUserId) {
        return new CapabilityCaller(workspaceId, memberUserId, false, via, credentialId, clientId, scopes, memberUserId,
                ipAddress, userAgent);
    }

    /** The user whose live permissions bound a read: none for a workspace key acting as itself. */
    public @Nullable UUID readerUserId() {
        return actsForWorkspace ? null : actorUserId;
    }
}
