package app.lightmove.api.confidentialreport.controller;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.ReportPreviewFormat;
import app.lightmove.api.confidentialreport.dto.DefaultTemplateRequest;
import app.lightmove.api.confidentialreport.dto.ReportTemplateChangeRequest;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.ReportTemplateSummaryResponse;
import app.lightmove.api.confidentialreport.dto.TemplateChoiceChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateLeftoversChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplatePartChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateRatingChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateReadAgainRequest;
import app.lightmove.api.confidentialreport.dto.TemplateRepeatChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateVersionRequest;
import app.lightmove.api.confidentialreport.model.ReportFile;
import app.lightmove.api.confidentialreport.service.ReportPreviewService;
import app.lightmove.api.confidentialreport.service.ReportTemplatePreviewService;
import app.lightmove.api.confidentialreport.service.ReportTemplateReview;
import app.lightmove.api.confidentialreport.service.ReportTemplateService;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The templates a confidential report is written in: Standard, built in, and the workspace's own, uploaded, read once,
 * confirmed and published. The list is any staff member's; everything else an admin's ({@code REPORT_TEMPLATE_MANAGE}).
 */
@RestController
@RequestMapping("/api/v1/report-templates")
@RequiredArgsConstructor
public class ReportTemplateController {

    private final ReportPreviewService previews;
    private final ReportTemplateService templates;
    private final ReportTemplateReview review;
    private final ReportTemplatePreviewService templatePreviews;

    /** Standard as a tagged Word file, without the credit line, to change in Word and upload as the firm's own. */
    @GetMapping("/standard/starting-point")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ResponseEntity<byte[]> standardStartingPoint(@AuthenticationPrincipal AuthPrincipal principal) {
        return ReportFileResponse.attachment(previews.startingPoint(principal.requireWorkspaceId()),
                ReportFileResponse.DOCX, "Standard confidential report.docx");
    }

    @GetMapping
    @RequireWorkspacePermission(WorkspaceAction.PROJECT_BROWSE)
    public List<ReportTemplateSummaryResponse> list(@AuthenticationPrincipal AuthPrincipal principal) {
        return templates.list(principal.requireWorkspaceId());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse upload(@AuthenticationPrincipal AuthPrincipal principal,
                                         @RequestParam("file") MultipartFile file,
                                         @RequestParam(value = "name", required = false) String name,
                                         HttpServletRequest httpRequest) {
        return templates.upload(principal.userId(), principal.requireWorkspaceId(), file, name, httpRequest);
    }

    /** The template new reports start in: a published one, or Standard where {@code templateId} is null. */
    @PutMapping("/default")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public void makeDefault(@AuthenticationPrincipal AuthPrincipal principal,
                            @RequestBody DefaultTemplateRequest request, HttpServletRequest httpRequest) {
        templates.makeDefault(principal.userId(), principal.requireWorkspaceId(), request.templateId(), httpRequest);
    }

    @GetMapping("/{templateId}")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse get(@AuthenticationPrincipal AuthPrincipal principal,
                                      @PathVariable UUID templateId) {
        return templates.get(principal.requireWorkspaceId(), templateId);
    }

    @PatchMapping("/{templateId}")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse change(@AuthenticationPrincipal AuthPrincipal principal,
                                         @PathVariable UUID templateId,
                                         @Valid @RequestBody ReportTemplateChangeRequest request,
                                         HttpServletRequest httpRequest) {
        return templates.change(principal.userId(), principal.requireWorkspaceId(), templateId, request, httpRequest);
    }

    @PutMapping(path = "/{templateId}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse replaceFile(@AuthenticationPrincipal AuthPrincipal principal,
                                              @PathVariable UUID templateId,
                                              @RequestParam("file") MultipartFile file,
                                              HttpServletRequest httpRequest) {
        return templates.replaceFile(principal.userId(), principal.requireWorkspaceId(), templateId, file,
                httpRequest);
    }

    @PostMapping("/{templateId}/read-again")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse readAgain(@AuthenticationPrincipal AuthPrincipal principal,
                                            @PathVariable UUID templateId,
                                            @Valid @RequestBody TemplateReadAgainRequest request) {
        return templates.readAgain(principal.userId(), principal.requireWorkspaceId(), templateId, request);
    }

    @PutMapping("/{templateId}/parts/{partId}")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse changePart(@AuthenticationPrincipal AuthPrincipal principal,
                                             @PathVariable UUID templateId, @PathVariable String partId,
                                             @Valid @RequestBody TemplatePartChangeRequest request,
                                             HttpServletRequest httpRequest) {
        return review.changePart(principal.userId(), principal.requireWorkspaceId(), templateId, partId, request,
                httpRequest);
    }

    @PostMapping("/{templateId}/parts/{partId}/confirm")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse confirmPart(@AuthenticationPrincipal AuthPrincipal principal,
                                              @PathVariable UUID templateId, @PathVariable String partId,
                                              @Valid @RequestBody TemplateVersionRequest request,
                                              HttpServletRequest httpRequest) {
        return review.confirmPart(principal.userId(), principal.requireWorkspaceId(), templateId, partId, request,
                httpRequest);
    }

    @PutMapping("/{templateId}/choices/{choiceId}")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse changeChoice(@AuthenticationPrincipal AuthPrincipal principal,
                                               @PathVariable UUID templateId, @PathVariable String choiceId,
                                               @Valid @RequestBody TemplateChoiceChangeRequest request,
                                               HttpServletRequest httpRequest) {
        return review.changeChoice(principal.userId(), principal.requireWorkspaceId(), templateId, choiceId, request,
                httpRequest);
    }

    @PutMapping("/{templateId}/repeats/{repeatId}")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse changeRepeat(@AuthenticationPrincipal AuthPrincipal principal,
                                               @PathVariable UUID templateId, @PathVariable String repeatId,
                                               @Valid @RequestBody TemplateRepeatChangeRequest request,
                                               HttpServletRequest httpRequest) {
        return review.changeRepeat(principal.userId(), principal.requireWorkspaceId(), templateId, repeatId, request,
                httpRequest);
    }

    @PutMapping("/{templateId}/leftovers")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse decideLeftovers(@AuthenticationPrincipal AuthPrincipal principal,
                                                  @PathVariable UUID templateId,
                                                  @Valid @RequestBody TemplateLeftoversChangeRequest request,
                                                  HttpServletRequest httpRequest) {
        return review.decideLeftovers(principal.userId(), principal.requireWorkspaceId(), templateId, request,
                httpRequest);
    }

    @PutMapping("/{templateId}/rating")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse changeRating(@AuthenticationPrincipal AuthPrincipal principal,
                                               @PathVariable UUID templateId,
                                               @Valid @RequestBody TemplateRatingChangeRequest request,
                                               HttpServletRequest httpRequest) {
        return review.changeRating(principal.userId(), principal.requireWorkspaceId(), templateId, request,
                httpRequest);
    }

    @PostMapping("/{templateId}/publish")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ReportTemplateResponse publish(@AuthenticationPrincipal AuthPrincipal principal,
                                          @PathVariable UUID templateId,
                                          @Valid @RequestBody TemplateVersionRequest request,
                                          HttpServletRequest httpRequest) {
        return templates.publish(principal.userId(), principal.requireWorkspaceId(), templateId, request,
                httpRequest);
    }

    /** The tagged copy: changed in Word and uploaded back, its tags are used as they are. */
    @GetMapping("/{templateId}/tagged")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ResponseEntity<byte[]> tagged(@AuthenticationPrincipal AuthPrincipal principal,
                                         @PathVariable UUID templateId) {
        ReportFile tagged = templates.tagged(principal.requireWorkspaceId(), templateId);
        return ReportFileResponse.attachment(tagged.content(), ReportFileResponse.DOCX, tagged.fileName());
    }

    @PostMapping("/{templateId}/preview")
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public ResponseEntity<byte[]> preview(@AuthenticationPrincipal AuthPrincipal principal,
                                          @PathVariable UUID templateId,
                                          @RequestParam(value = "format", defaultValue = "pdf") String format,
                                          HttpServletRequest httpRequest) {
        ReportPreviewFormat asked = ApiValueEnum.require(ReportPreviewFormat.class, format, "preview format");
        ReportFile preview = templatePreviews.preview(principal.userId(), principal.requireWorkspaceId(), templateId,
                asked, httpRequest);
        return ReportFileResponse.attachment(preview.content(),
                asked == ReportPreviewFormat.PDF ? MediaType.APPLICATION_PDF : ReportFileResponse.DOCX,
                preview.fileName());
    }

    @DeleteMapping("/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequireWorkspacePermission(WorkspaceAction.REPORT_TEMPLATE_MANAGE)
    public void delete(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID templateId,
                       HttpServletRequest httpRequest) {
        templates.delete(principal.userId(), principal.requireWorkspaceId(), templateId, httpRequest);
    }
}
