package app.lightmove.api.confidentialreport.controller;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.ReportPreviewFormat;
import app.lightmove.api.confidentialreport.dto.ReportPreviewRequest;
import app.lightmove.api.confidentialreport.dto.ReportSettingsResponse;
import app.lightmove.api.confidentialreport.dto.UpdateReportSettingsRequest;
import app.lightmove.api.confidentialreport.service.ReportPreviewService;
import app.lightmove.api.confidentialreport.service.ReportSettingsService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Settings → Confidential report templates → Standard: its branding, read by any staff member (a report is drawn in
 * it) and changed by REPORT_TEMPLATE_MANAGE, with a preview on a fictional candidate.
 */
@RestController
@RequestMapping("/api/v1/report-settings")
@RequiredArgsConstructor
public class ReportSettingsController {

    private final ReportSettingsService settings;
    private final ReportPreviewService previews;

    @GetMapping
    @RequireWorkspacePermission(WorkspaceAction.PROJECT_BROWSE)
    public ReportSettingsResponse get(@AuthenticationPrincipal AuthPrincipal principal) {
        return settings.get(principal.requireWorkspaceId());
    }

    @PutMapping
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportSettingsResponse update(@AuthenticationPrincipal AuthPrincipal principal,
                                         @Valid @RequestBody UpdateReportSettingsRequest request,
                                         HttpServletRequest httpRequest) {
        return settings.update(principal.userId(), principal.requireWorkspaceId(), request, httpRequest);
    }

    @PutMapping(path = "/print-logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportSettingsResponse uploadPrintLogo(@AuthenticationPrincipal AuthPrincipal principal,
                                                  @RequestParam("file") MultipartFile file,
                                                  HttpServletRequest httpRequest) {
        return settings.uploadPrintLogo(principal.userId(), principal.requireWorkspaceId(), file, httpRequest);
    }

    @DeleteMapping("/print-logo")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportSettingsResponse removePrintLogo(@AuthenticationPrincipal AuthPrincipal principal,
                                                  HttpServletRequest httpRequest) {
        return settings.removePrintLogo(principal.userId(), principal.requireWorkspaceId(), httpRequest);
    }

    /** The firm's own logo, which the page shows; private to the workspace's staff, so cached by no one else. */
    @GetMapping("/print-logo")
    @RequireWorkspacePermission(WorkspaceAction.PROJECT_BROWSE)
    public ResponseEntity<byte[]> printLogo(@AuthenticationPrincipal AuthPrincipal principal) {
        return settings.printLogoOf(principal.requireWorkspaceId())
                .map(logo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(logo.contentType()))
                        .cacheControl(CacheControl.noStore().cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(logo.content()))
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    /** Standard on a fictional candidate in the branding on screen, saved or not: a PDF, or Word with {@code ?format=docx}. */
    @PostMapping("/preview")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ResponseEntity<byte[]> preview(@AuthenticationPrincipal AuthPrincipal principal,
                                          @Valid @RequestBody ReportPreviewRequest request,
                                          @RequestParam(required = false) String format,
                                          HttpServletRequest httpRequest) {
        ReportPreviewFormat asked = ApiValueEnum.parse(ReportPreviewFormat.class, format, ReportPreviewFormat.PDF,
                "preview format");
        byte[] preview = previews.preview(principal.userId(), principal.requireWorkspaceId(), request, asked,
                httpRequest);
        return asked == ReportPreviewFormat.PDF
                ? ReportFileResponse.attachment(preview, MediaType.APPLICATION_PDF, "Confidential report preview.pdf")
                : ReportFileResponse.attachment(preview, ReportFileResponse.DOCX, "Confidential report preview.docx");
    }
}
