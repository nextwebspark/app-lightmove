package app.lightmove.api.core.config;

import java.time.Duration;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * The PDF converter — {@code lightmove.pdf-converter.*}, our own Gotenberg service ({@code ops/pdf-converter}). A
 * blank {@code url} is a deployment without one, which offers no PDF; {@code audience} is what each call's Google ID
 * token names on Cloud Run, and blank sends none, as a local container wants.
 */
public record PdfConverterSettings(
        String url,
        String audience,
        /** Also how long a conversion waits for one of the {@code maxConcurrentConversions} before it is refused. */
        @DefaultValue("5s") Duration connectTimeout,
        /** Above the converter's own {@code --api-timeout}, so a slow conversion answers its 503 before this gives up. */
        @DefaultValue("60s") Duration readTimeout,
        /**
         * Under the 32 MiB Cloud Run lets through in a response it buffers, as it does Gotenberg's: a PDF between the
         * two is refused as not convertible rather than offered a retry that could never succeed.
         */
        @DefaultValue("30MB") DataSize maxOutputSize,
        /** Each conversion holds its PDF in memory until it is sent, so one API instance runs at most this many. */
        @DefaultValue("4") int maxConcurrentConversions
) {

    public PdfConverterSettings {
        if (connectTimeout == null || connectTimeout.isNegative() || connectTimeout.isZero()
                || readTimeout == null || readTimeout.isNegative() || readTimeout.isZero()) {
            throw new IllegalArgumentException("lightmove.pdf-converter timeouts must be positive");
        }
        if (maxOutputSize == null || maxOutputSize.toBytes() < 1 || maxOutputSize.toBytes() >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "lightmove.pdf-converter.max-output-size must be positive and under 2 GB");
        }
        if (maxConcurrentConversions < 1) {
            throw new IllegalArgumentException("lightmove.pdf-converter.max-concurrent-conversions must be at least 1");
        }
    }

    public boolean isConfigured() {
        return url != null && !url.isBlank();
    }

    public boolean isAuthenticated() {
        return audience != null && !audience.isBlank();
    }
}
