package app.lightmove.api.core.pdf.config;

import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.PdfConverterSettings;
import app.lightmove.api.core.pdf.service.GotenbergPdfConverter;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.pdf.service.UnconfiguredPdfConverter;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.IdTokenProvider;
import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The one {@link PdfConverter}. No URL leaves PDFs unoffered rather than failing the boot; an audience the application
 * default credentials cannot mint an ID token for does fail it, since every call would then be refused at Cloud Run.
 */
@Slf4j
@Configuration
public class PdfConverterConfig {

    @Bean
    PdfConverter pdfConverter(LightMoveProperties properties) throws IOException {
        PdfConverterSettings settings = properties.pdfConverter();
        if (settings == null || !settings.isConfigured()) {
            log.info("No PDF converter is configured (lightmove.pdf-converter.url), so no document downloads as a PDF.");
            return new UnconfiguredPdfConverter();
        }
        if (!settings.isAuthenticated()) {
            log.info("Documents convert to PDF at {}, with no ID token", settings.url());
            return new GotenbergPdfConverter(settings, null);
        }
        GoogleCredentials credentials = GoogleCredentials.getApplicationDefault();
        if (!(credentials instanceof IdTokenProvider idTokenProvider)) {
            throw new IllegalStateException("lightmove.pdf-converter.audience is set, but the application default "
                    + "credentials (" + credentials.getClass().getSimpleName() + ") cannot mint an ID token");
        }
        log.info("Documents convert to PDF at {}, with an ID token for its audience", settings.url());
        return new GotenbergPdfConverter(settings, idTokenProvider);
    }
}
