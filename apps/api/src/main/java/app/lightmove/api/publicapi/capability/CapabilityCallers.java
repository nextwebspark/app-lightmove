package app.lightmove.api.publicapi.capability;

import app.lightmove.api.core.capability.CallerVia;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.security.apikey.ApiKeyKind;
import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.core.security.apikey.PublicReader;
import app.lightmove.api.core.security.service.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The public API's caller as a capability sees it, and back as the reads see it. */
@Component
@RequiredArgsConstructor
public class CapabilityCallers {

    private final ClientIpResolver clientIps;

    public CapabilityCaller of(ApiKeyPrincipal key, HttpServletRequest request) {
        boolean service = key.kind() == ApiKeyKind.SERVICE;
        return new CapabilityCaller(key.workspaceId(), service ? null : key.ownerUserId(),
                service ? CallerVia.API_KEY_SERVICE : CallerVia.API_KEY_PERSONAL, key.keyId(), null,
                Set.copyOf(key.scopes()), clientIps.resolve(request), request.getHeader("User-Agent"));
    }

    public static PublicReader readerOf(CapabilityCaller caller) {
        return new PublicReader(caller.workspaceId(), caller.userId(), caller.scopes());
    }
}
