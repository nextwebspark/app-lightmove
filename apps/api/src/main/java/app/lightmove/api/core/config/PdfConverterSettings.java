package app.lightmove.api.core.config;

import java.time.Duration;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * The PDF converter — {@code lightmove.pdf-converter.*}, our own Gotenberg service ({@code ops/pdf-converter}). A blank
 * {@code url} is a deployment without one, where every PDF is refused as unavailable; {@code audience} is what each
 * call's Google ID token names on Cloud Run, and blank sends none, as a local container wants.
 */
public record PdfConverterSettings(
        String url,
        String audience,
        @DefaultValue("5s") Duration connectTimeout,
        /** Above the converter's own {@code --api-timeout}, so a slow conversion answers its 503 before this gives up. */
        @DefaultValue("60s") Duration readTimeout,
        /** As large as a person's document may be ({@code lightmove.person-documents.max-file-size-bytes}). */
        @DefaultValue("20MB") DataSize maxInputSize,
        /** A small file can unfold into a huge PDF; past this it is refused rather than held in memory. */
        @DefaultValue("50MB") DataSize maxOutputSize
) {

    public PdfConverterSettings {
        if (connectTimeout == null || connectTimeout.isNegative() || connectTimeout.isZero()
                || readTimeout == null || readTimeout.isNegative() || readTimeout.isZero()) {
            throw new IllegalArgumentException("lightmove.pdf-converter timeouts must be positive");
        }
        if (maxInputSize == null || maxInputSize.toBytes() < 1 || maxOutputSize == null || maxOutputSize.toBytes() < 1
                || maxOutputSize.toBytes() >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("lightmove.pdf-converter sizes must be positive and under 2 GB");
        }
    }

    public boolean isConfigured() {
        return url != null && !url.isBlank();
    }

    public boolean isAuthenticated() {
        return audience != null && !audience.isBlank();
    }
}
