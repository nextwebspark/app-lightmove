package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportPreviewFormat;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportFile;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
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
 * An uploaded template drawn on the fictional candidate Standard's preview uses, from its tagged copy as it stands, in
 * the workspace's branding and prepared by the admin looking at it. A template carrying Standard's own tags is filled
 * as Standard is. A PDF spends the same budget as any document downloaded as a PDF; Word does not.
 */
@Service
@RequiredArgsConstructor
public class ReportTemplatePreview {

    private final ReportTemplateService templates;
    private final ReportTemplateFiles files;
    private final DocxTemplateRenderer renderer;
    private final ReportBrandingReader branding;
    private final FirmService firms;
    private final UserRepository users;
    private final PdfConverter pdfConverter;
    private final RateLimitGuard rateLimit;
    private final Clock clock;

    public ReportFile preview(UUID userId, UUID workspaceId, UUID templateId, ReportPreviewFormat format,
                              HttpServletRequest httpRequest) {
        ReportTemplate template = templates.templateOf(workspaceId, templateId);
        ReportTemplateVersion version = templates.currentOf(template);
        TemplateMapping mapping = version.getMapping();
        if (version.getTaggedStorageKey() == null || mapping == null) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        if (format == ReportPreviewFormat.PDF) {
            rateLimit.checkDocumentPdfConversion(userId, httpRequest);
        }
        ReportBranding brand = branding.brandingOf(workspaceId);
        ReportConsultant consultant = consultantOf(userId);
        String clientLabel = ReportWording.clientLabel(firms.brandOf(workspaceId).mode());
        LocalDate today = LocalDate.now(clock);
        TemplateFields fields;
        if (mapping.standardTags()) {
            ConfidentialReport sample = SampleConfidentialReport.of(today, clientLabel, consultant);
            fields = StandardReportFields.of(sample, brand);
        } else {
            TemplateRanges ranges = new TemplateRanges(DocxOutline.of(DocxPackage.read(
                    files.read(version.getOriginalStorageKey()))));
            fields = TemplatePreviewFields.of(mapping, TemplateTagger.customTags(mapping, ranges), brand, consultant,
                    today, clientLabel);
        }
        byte[] docx = renderer.render(files.read(version.getTaggedStorageKey()), fields,
                new DocxProperties("Preview: " + template.getName(), "", consultant.name(), brand.firmName()))
                .content();
        String name = template.getName() + " preview";
        if (format == ReportPreviewFormat.DOCX) {
            return new ReportFile(name + ".docx", docx);
        }
        return new ReportFile(name + ".pdf", pdfConverter.toPdf(new ByteArrayInputStream(docx), DocumentFormat.DOCX));
    }

    private ReportConsultant consultantOf(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        return new ReportConsultant(user.getFullName(), user.getTitle(), user.getEmail(), user.getPhone());
    }
}
