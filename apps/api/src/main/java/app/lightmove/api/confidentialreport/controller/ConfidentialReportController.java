package app.lightmove.api.confidentialreport.controller;

import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportResponse;
import app.lightmove.api.confidentialreport.dto.StartConfidentialReportRequest;
import app.lightmove.api.confidentialreport.model.ReportFile;
import app.lightmove.api.confidentialreport.service.ConfidentialReportPdfService;
import app.lightmove.api.confidentialreport.service.ConfidentialReportService;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.rbac.RequireProjectPermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A candidate's confidential report for the position, from the Assessment tab; the position's staff only. */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/candidates/{candidateId}/confidential-report")
@RequiredArgsConstructor
public class ConfidentialReportController {

    private final ConfidentialReportService reports;
    private final ConfidentialReportPdfService pdfs;

    @GetMapping
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public ConfidentialReportResponse read(@AuthenticationPrincipal AuthPrincipal principal,
                                           @PathVariable UUID projectId, @PathVariable UUID candidateId) {
        return reports.read(principal.requireWorkspaceId(), projectId, candidateId);
    }

    /** Answers at once with the draft queued; the Assessment tab polls until it is ready. */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public ConfidentialReportResponse start(@AuthenticationPrincipal AuthPrincipal principal,
                                            @PathVariable UUID projectId, @PathVariable UUID candidateId,
                                            @Valid @RequestBody StartConfidentialReportRequest request,
                                            HttpServletRequest httpRequest) {
        return reports.start(principal.userId(), principal.requireWorkspaceId(), projectId, candidateId, request,
                httpRequest);
    }

    @PutMapping("/draft")
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public ConfidentialReportResponse keep(@AuthenticationPrincipal AuthPrincipal principal,
                                           @PathVariable UUID projectId, @PathVariable UUID candidateId,
                                           @Valid @RequestBody ConfidentialReportDraftRequest request) {
        return reports.keep(principal.requireWorkspaceId(), projectId, candidateId, request);
    }

    @PostMapping("/create")
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public ConfidentialReportResponse create(@AuthenticationPrincipal AuthPrincipal principal,
                                             @PathVariable UUID projectId, @PathVariable UUID candidateId,
                                             @Valid @RequestBody ConfidentialReportDraftRequest request,
                                             HttpServletRequest httpRequest) {
        return reports.create(principal.userId(), principal.requireWorkspaceId(), projectId, candidateId, request,
                httpRequest);
    }

    /** The created report as a PDF, the attachments pinned at Create after its last page; the DOCX is in Documents. */
    @GetMapping("/pdf")
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID projectId,
                                      @PathVariable UUID candidateId, HttpServletRequest httpRequest) {
        ReportFile pdf = pdfs.pdfOf(principal.userId(), principal.requireWorkspaceId(), projectId, candidateId,
                httpRequest);
        return ReportFileResponse.attachment(pdf.content(), MediaType.APPLICATION_PDF, pdf.fileName());
    }

    /** The draft with the panel's edits, unsaved, as a PDF of the report alone; nothing is kept or filed. */
    @PostMapping("/preview")
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public ResponseEntity<byte[]> preview(@AuthenticationPrincipal AuthPrincipal principal,
                                          @PathVariable UUID projectId, @PathVariable UUID candidateId,
                                          @Valid @RequestBody ConfidentialReportDraftRequest request,
                                          HttpServletRequest httpRequest) {
        ReportFile pdf = pdfs.previewOf(principal.userId(), principal.requireWorkspaceId(), projectId, candidateId,
                request, httpRequest);
        return ReportFileResponse.attachment(pdf.content(), MediaType.APPLICATION_PDF, pdf.fileName());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequireProjectPermission(ProjectAction.WORK_EXECUTE)
    public void discard(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID projectId,
                        @PathVariable UUID candidateId, HttpServletRequest httpRequest) {
        reports.discard(principal.userId(), principal.requireWorkspaceId(), projectId, candidateId, httpRequest);
    }
}
