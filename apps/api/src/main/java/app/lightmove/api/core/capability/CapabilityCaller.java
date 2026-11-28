package app.lightmove.api.core.capability;

import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.tenant.TenantPrincipal;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Whoever calls a capability, whichever door they came through: the workspace every read and write is scoped to, the
 * user whose live permissions bound it — none for a workspace key — and the scopes that are its ceiling.
 */
public record CapabilityCaller(
        UUID workspaceId,
        @Nullable UUID userId,
        CallerVia via,
        /** The key, or the OAuth grant behind a token. */
        UUID credentialId,
        /** The OAuth client's id; none for a key. */
        @Nullable String clientId,
        Set<ApiKeyScope> scopes,
        @Nullable String ipAddress,
        @Nullable String userAgent
) implements TenantPrincipal {

    public CapabilityCaller {
        scopes = Set.copyOf(scopes);
    }

    public boolean holds(ApiKeyScope scope) {
        return scopes.contains(scope);
    }

    /** A workspace key: no user's permissions bound it. */
    public boolean isService() {
        return userId == null;
    }
}
