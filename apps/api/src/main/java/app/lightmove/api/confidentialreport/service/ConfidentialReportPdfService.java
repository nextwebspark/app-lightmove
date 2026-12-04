package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.model.FiledDocument;
import app.lightmove.api.candidate.model.PdfDocumentFile;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.candidate.service.PersonDocumentService;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.model.CandidateConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportFile;
import app.lightmove.api.confidentialreport.repository.CandidateConfidentialReportRepository;
import app.lightmove.api.confidentialreport.service.ReportAttachments.CarriedDocument;
import app.lightmove.api.confidentialreport.service.ReportPdfBinder.PdfAttachment;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.pdf.service.PdfConverter;
import app.lightmove.api.core.ratelimit.service.RateLimitGuard;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * A report as a PDF: a created one as the client receives it, the newest version then each attachment pinned at Create;
 * a draft's preview, the report alone with the panel's edits, saved nowhere. A restricted person's report never leaves.
 * Each Word attachment the converter lays out spends the conversion budget as its own download would.
 */
@Service
@RequiredArgsConstructor
public class ConfidentialReportPdfService {

    private static final Map<PersonDocumentCategory, String> BOOKMARKS = Map.of(
            PersonDocumentCategory.CV, "Curriculum vitae",
            PersonDocumentCategory.COVER_LETTER, "Cover letter",
            PersonDocumentCategory.REFERENCE, "Reference",
            PersonDocumentCategory.CERTIFICATE, "Certificate",
            PersonDocumentCategory.ASSESSMENT, "Assessment");

    private static final Pattern SEPARATORS = Pattern.compile("[\\s_]+");

    private final CandidateConfidentialReportRepository reports;
    private final CandidateService candidates;
    private final PersonDocumentService documents;
    private final ReportAttachments attachments;
    private final ReportPdfBinder binder;
    private final ConfidentialReportFiler filer;
    private final PdfConverter pdfConverter;
    private final RateLimitGuard rateLimit;
    private final AuditService audit;

    public ReportFile pdfOf(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                            HttpServletRequest httpRequest) {
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        candidates.dossierOf(workspaceId, projectId, candidateId);
        UUID personId = candidate.personId();
        CandidateConfidentialReport report = reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, personId)
                .filter(found -> found.getPersonDocumentId() != null)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        UUID documentId = report.getPersonDocumentId();
        List<FiledDocument> onFile = documents.filedDocumentsOf(workspaceId, personId);
        FiledDocument filed = onFile.stream()
                .filter(document -> document.documentId().equals(documentId))
                .findFirst()
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        List<CarriedDocument> carried = attachments.stillOnFile(workspaceId, personId, onFile,
                report.getAttachments());
        carried.stream().filter(each -> ReportPdfBinder.isConverted(each.format()))
                .forEach(each -> rateLimit.checkDocumentPdfConversion(userId, httpRequest));
        PdfDocumentFile reportPdf = documents.pdfOf(userId, workspaceId, personId, documentId,
                filed.latestVersionId(), httpRequest);
        byte[] content = bytesOf(reportPdf);
        if (carried.isEmpty()) {
            return new ReportFile(reportPdf.fileName(), content);
        }
        byte[] bound = binder.bind(content, carried.stream()
                .map(each -> new PdfAttachment(each.document().documentId(), bookmarkOf(each.document()),
                        each.format(), () -> documents.open(each.version().file())))
                .toList());
        carried.forEach(each -> documents.recordCarriedInPdf(userId, workspaceId, personId, each.version(),
                documentId, httpRequest));
        return new ReportFile(reportPdf.fileName(), bound);
    }

    /**
     * The draft as it stands on the panel, its edits applied but not kept, drawn as Create would draw it. Read at the
     * version the panel holds, so it never shows a colleague's draft under the researcher's edits.
     */
    public ReportFile previewOf(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                ConfidentialReportDraftRequest edits, HttpServletRequest httpRequest) {
        CandidateResponse candidate = candidates.get(workspaceId, projectId, candidateId, ProjectAudience.STAFF);
        candidates.dossierOf(workspaceId, projectId, candidateId);
        CandidateConfidentialReport report = ConfidentialReportService.reviewableAt(reports
                .findByWorkspaceIdAndProjectIdAndPersonId(workspaceId, projectId, candidate.personId())
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND)), edits.version());
        ReportDraft draft = filer.placedFor(report, ReportDraftEdits.apply(report.getDraft(), edits));
        ConfidentialReportService.refuseUnnamed(draft);
        if (!pdfConverter.converts(DocumentFormat.DOCX)) {
            throw ApiException.of(ErrorCode.DOCUMENT_PDF_UNAVAILABLE);
        }
        rateLimit.checkDocumentPdfConversion(userId, httpRequest);
        byte[] docx = filer.docxOf(userId, report, draft, candidate);
        byte[] pdf = pdfConverter.toPdf(new ByteArrayInputStream(docx), DocumentFormat.DOCX);
        audit.projectEvent(ProjectEventType.CONFIDENTIAL_REPORT_PREVIEWED, userId, workspaceId, projectId, httpRequest)
                .detail("candidateId", candidateId.toString())
                .record();
        return new ReportFile(ConfidentialReportFiler.previewFileNameOf(
                draft.valueOf(DraftFieldKey.CANDIDATE_NAME).orElseThrow()), pdf);
    }

    /**
     * "Curriculum vitae"; "Reference – Al Rostamani Group" for a reference titled "Reference_Al_Rostamani_Group": the
     * kind of document, then what its title says beyond that.
     */
    static String bookmarkOf(FiledDocument document) {
        String kind = BOOKMARKS.get(document.category());
        if (document.category() == PersonDocumentCategory.CV) {
            return kind;
        }
        String title = SEPARATORS.matcher(StringUtils.hasText(document.title()) ? document.title() : "")
                .replaceAll(" ").strip();
        if (kind == null) {
            return title.isEmpty() ? document.latest().fileName() : title;
        }
        String rest = title.regionMatches(true, 0, kind, 0, kind.length())
                && (title.length() == kind.length() || title.charAt(kind.length()) == ' ')
                ? title.substring(kind.length()).strip() : title;
        return rest.isEmpty() ? kind : kind + " – " + rest;
    }

    private static byte[] bytesOf(PdfDocumentFile pdf) {
        try (InputStream content = pdf.content().get()) {
            return content.readAllBytes();
        } catch (IOException failure) {
            throw new UncheckedIOException("could not read a confidential report's PDF", failure);
        }
    }
}
