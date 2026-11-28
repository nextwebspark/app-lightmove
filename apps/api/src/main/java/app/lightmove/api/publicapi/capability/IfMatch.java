package app.lightmove.api.publicapi.capability;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The {@code If-Match} a destructive call came with, read only once the gate has let the caller through, so a caller
 * who may not call the route learns nothing from how its header is answered.
 */
public record IfMatch(@Nullable String header) {

    /** One strong entity tag, as RFC 9110 compares them for If-Match; a weak one never matches. */
    private static final Pattern STRONG_VERSION_TAG = Pattern.compile("\\s*\"(\\d{1,18})\"\\s*");

    /** Missing is 428; anything but one strong tag of ours — a weak one, {@code *}, a list — can never match: 412. */
    public long requiredVersion() {
        if (header == null || header.isBlank()) {
            throw ApiException.of(ErrorCode.PRECONDITION_REQUIRED);
        }
        Matcher tag = STRONG_VERSION_TAG.matcher(header);
        if (!tag.matches()) {
            throw ApiException.of(ErrorCode.PRECONDITION_FAILED);
        }
        return Long.parseLong(tag.group(1));
    }
}
