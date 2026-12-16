package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportLogoKind;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportLogo;
import app.lightmove.api.confidentialreport.model.ReportSettings;
import app.lightmove.api.core.storage.model.EmailImage;
import app.lightmove.api.core.storage.model.EncodedImage;
import app.lightmove.api.core.storage.service.EmailImageService;
import app.lightmove.api.workspace.model.FirmBrand;
import app.lightmove.api.workspace.service.FirmService;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * The branding a report is drawn in. The logo is the print logo where an admin uploaded one, else the copy of the
 * workspace logo the email signatures already keep — never the logo's own address, fetched while a report renders —
 * else none, and the firm's name stands in. Reads the bucket and may copy the logo in, so never inside a transaction.
 */
@Service
@RequiredArgsConstructor
public class ReportBrandingReader {

    private final ReportSettingsService settings;
    private final FirmService firms;
    private final EmailImageService emailImages;

    public ReportBranding brandingOf(UUID workspaceId) {
        ReportSettings saved = settings.settingsOf(workspaceId);
        return brandingOf(workspaceId, saved, saved.getAccentColour(), saved.isShowCreditLine());
    }

    /** With colours and a credit line not yet saved, as the settings page previews them. */
    public ReportBranding brandingOf(UUID workspaceId, String accentColour, boolean creditLine) {
        return brandingOf(workspaceId, settings.settingsOf(workspaceId), accentColour, creditLine);
    }

    private ReportBranding brandingOf(UUID workspaceId, ReportSettings saved, String accentColour,
                                      boolean creditLine) {
        FirmBrand firm = firms.brandOf(workspaceId);
        return new ReportBranding(firm.name(), logoOf(workspaceId, saved, firm), accentColour, creditLine);
    }

    private ReportLogo logoOf(UUID workspaceId, ReportSettings saved, FirmBrand firm) {
        Optional<ReportLogo> printLogo = saved.printLogo()
                .map(logo -> new ReportLogo(ReportLogoKind.PRINT, settings.read(logo)));
        if (printLogo.isPresent()) {
            return printLogo.get();
        }
        return emailImages.logoOf(workspaceId, firm.logoUrl())
                .map(logo -> new ReportLogo(ReportLogoKind.WORKSPACE, encodedOf(logo)))
                .orElse(ReportLogo.NONE);
    }

    private EncodedImage encodedOf(EmailImage logo) {
        try (InputStream content = emailImages.open(logo)) {
            return new EncodedImage(content.readAllBytes(), logo.getContentType(), logo.getWidth(), logo.getHeight());
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read the workspace logo's copy", failure);
        }
    }
}
