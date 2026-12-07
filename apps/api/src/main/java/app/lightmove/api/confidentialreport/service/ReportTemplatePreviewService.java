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
import app.lightmove.api.core.docx.model.TemplateSyntaxException;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.ratelimit.service.RateLimitGuard;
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
 * An uploaded template drawn on the fictional candidate Standard's preview uses, in the workspace's branding and
 * prepared by the admin looking at it. A PDF spends the same budget as any document downloaded as a PDF.
 */
@Service
@RequiredArgsConstructor
public class ReportTemplatePreviewService {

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
        ReportTemplateVersion version = ReportTemplateService.taggedOf(templates.currentOf(template));
        TemplateMapping mapping = version.getMapping();
        if (format == ReportPreviewFormat.PDF) {
            if (!pdfConverter.converts(DocumentFormat.DOCX)) {
                throw ApiException.of(ErrorCode.DOCUMENT_PDF_UNAVAILABLE);
            }
            rateLimit.checkDocumentPdfConversion(userId, httpRequest);
        }
        ReportBranding brand = branding.brandingOf(workspaceId);
        ReportConsultant consultant = ReportConsultant.of(users.findById(userId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND)));
        ConfidentialReport sample = SampleConfidentialReport.of(LocalDate.now(clock),
                ReportWording.clientLabel(firms.brandOf(workspaceId).mode()), consultant);
        TemplateFields fields;
        if (mapping.standardTags()) {
            fields = StandardReportFields.of(sample, brand);
        } else {
            TemplateRanges ranges = TemplateRanges.of(DocxOutline.of(DocxPackage.read(
                    files.read(version.getOriginalStorageKey()))));
            fields = TemplateReportFields.sample(mapping, TemplateTagger.customTags(mapping, ranges), sample, brand);
        }
        byte[] docx;
        try {
            docx = renderer.render(files.read(version.getTaggedStorageKey()), fields,
                    new DocxProperties("Preview: " + template.getName(), "", consultant.name(), brand.firmName()))
                    .content();
        } catch (TemplateSyntaxException | IllegalArgumentException broken) {
            throw new ApiException(ErrorCode.CONFIDENTIAL_REPORT_TEMPLATE_BROKEN, broken.getMessage());
        }
        String name = template.getName() + " preview";
        if (format == ReportPreviewFormat.DOCX) {
            return new ReportFile(name + ".docx", docx);
        }
        return new ReportFile(name + ".pdf", pdfConverter.toPdf(new ByteArrayInputStream(docx), DocumentFormat.DOCX));
    }
}
