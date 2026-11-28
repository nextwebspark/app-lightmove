package app.lightmove.api.publicapi.capability;

import app.lightmove.api.core.capability.CallerVia;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.security.apikey.ApiKeyKind;
import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.core.security.apikey.PublicReader;
import app.lightmove.api.core.security.service.ClientIpResolver;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** The public API's caller as a capability sees it, and back as the reads see it. */
@Component
@RequiredArgsConstructor
public class CapabilityCallers {

    private final ClientIpResolver clientIps;

    /** The header an integration names the member it acts for with; a workspace key's alone, and only narrowing. */
    public static final String ON_BEHALF_OF = "Uncava-On-Behalf-Of";

    public CapabilityCaller of(ApiKeyPrincipal key, HttpServletRequest request) {
        boolean service = key.kind() == ApiKeyKind.SERVICE;
        return new CapabilityCaller(key.workspaceId(), service ? key.serviceUserId() : key.ownerUserId(), service,
                service ? CallerVia.API_KEY_SERVICE : CallerVia.API_KEY_PERSONAL, key.keyId(), null,
                Set.copyOf(key.scopes()), onBehalfOf(request), clientIps.resolve(request),
                request.getHeader("User-Agent"));
    }

    /** Checked by the gate, after the scope: here only read, a malformed one refused as one the gate would refuse. */
    private static @Nullable UUID onBehalfOf(HttpServletRequest request) {
        String header = request.getHeader(ON_BEHALF_OF);
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(header.strip());
        } catch (IllegalArgumentException notAUuid) {
            throw ApiException.of(ErrorCode.API_KEY_ON_BEHALF_OF_INVALID);
        }
    }

    public static PublicReader readerOf(CapabilityCaller caller) {
        return new PublicReader(caller.workspaceId(), caller.readerUserId(), caller.scopes());
    }
}
