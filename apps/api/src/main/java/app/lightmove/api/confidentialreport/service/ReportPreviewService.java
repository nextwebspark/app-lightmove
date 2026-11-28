package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportPreviewFormat;
import app.lightmove.api.confidentialreport.dto.ReportPreviewRequest;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.ratelimit.service.RateLimitGuard;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import app.lightmove.api.workspace.service.FirmService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Standard on a fictional candidate, in branding the admin has not saved yet, prepared by the admin looking at it. A
 * PDF goes through the converter and spends the same budget as any document downloaded as a PDF; Word does not.
 */
@Service
@RequiredArgsConstructor
public class ReportPreviewService {

    private final ReportBrandingReader branding;
    private final ReportSettingsService settings;
    private final StandardReportRenderer renderer;
    private final StandardReportTemplate template;
    private final FirmService firms;
    private final UserRepository users;
    private final PdfConverter pdfConverter;
    private final RateLimitGuard rateLimit;
    private final Clock clock;

    public byte[] preview(UUID userId, UUID workspaceId, ReportPreviewRequest request, ReportPreviewFormat format,
                          HttpServletRequest httpRequest) {
        if (format == ReportPreviewFormat.PDF) {
            rateLimit.checkDocumentPdfConversion(userId, httpRequest);
        }
        ReportBranding draft = branding.brandingOf(workspaceId, ReportAccent.normalised(request.accentColour()),
                request.showCreditLine());
        String clientLabel = ReportWording.clientLabel(firms.brandOf(workspaceId).mode());
        byte[] docx = renderer.render(SampleConfidentialReport.of(LocalDate.now(clock), clientLabel,
                consultantOf(userId)), draft);
        if (format == ReportPreviewFormat.DOCX) {
            return docx;
        }
        return pdfConverter.toPdf(new ByteArrayInputStream(docx), DocumentFormat.DOCX);
    }

    /** The tagged Standard template in the workspace's saved accent, for an admin to start their own from. */
    public byte[] startingPoint(UUID workspaceId) {
        return template.startingPoint(settings.settingsOf(workspaceId).getAccentColour());
    }

    private ReportConsultant consultantOf(UUID userId) {
        User user = users.findById(userId).orElseThrow();
        return new ReportConsultant(user.getFullName(), user.getTitle(), user.getEmail(), user.getPhone());
    }
}
