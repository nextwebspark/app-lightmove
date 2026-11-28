package app.lightmove.api.confidentialreport.controller;

import app.lightmove.api.confidentialreport.service.ReportPreviewService;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The templates a confidential report is written in; Standard is built in, so for now its starting point is all. */
@RestController
@RequestMapping("/api/v1/report-templates")
@RequiredArgsConstructor
public class ReportTemplateController {

    private final ReportPreviewService previews;

    /** Standard as a tagged Word file, without the credit line, to change in Word and upload as the firm's own. */
    @GetMapping("/standard/starting-point")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ResponseEntity<byte[]> standardStartingPoint(@AuthenticationPrincipal AuthPrincipal principal) {
        return ReportFileResponse.attachment(previews.startingPoint(principal.requireWorkspaceId()),
                ReportFileResponse.DOCX, "Standard confidential report.docx");
    }
}
