package app.lightmove.api.candidate.controller;

import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import app.lightmove.api.candidate.dto.SubjectAccessPreviewResponse;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.candidate.model.SubjectAccessArchive;
import app.lightmove.api.candidate.service.PersonDataRequests;
import app.lightmove.api.candidate.service.PersonSubjectAccessService;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.export.service.ZipArchiveWriter;
import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.RequireWorkspacePermission;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * Everything held on one person as a zip, to answer their subject access request (#919): an admin's alone. The request
 * it answers, named in the query, rides on the audit line.
 */
@RestController
@RequestMapping("/api/v1/candidates/{personId}")
@RequiredArgsConstructor
@ConditionalOnProperty(name = DataProtectionSettings.SWITCH, havingValue = "true")
public class PersonSubjectAccessController {

    private final PersonSubjectAccessService subjectAccess;
    private final PersonDataRequests dataRequests;

    @GetMapping("/subject-access-preview")
    @RequireWorkspacePermission(WorkspaceAction.PERSON_SUBJECT_ACCESS)
    public SubjectAccessPreviewResponse preview(@AuthenticationPrincipal AuthPrincipal principal,
                                                @PathVariable UUID personId) {
        return new SubjectAccessPreviewResponse(
                dataRequests.lastAskedOn(principal.requireWorkspaceId(), personId, PrivacyRequestKind.COPY));
    }

    @GetMapping("/subject-access-export")
    @RequireWorkspacePermission(WorkspaceAction.PERSON_SUBJECT_ACCESS)
    public ResponseEntity<StreamingResponseBody> export(
            @AuthenticationPrincipal AuthPrincipal principal,
            @PathVariable UUID personId,
            @RequestParam(required = false) @Size(max = DataRequest.MAX_REFERENCE)
            @Pattern(regexp = DataRequest.REFERENCE_PATTERN, message = DataRequest.REFERENCE_RULE)
            String requestReference,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestReceivedOn,
            HttpServletRequest httpRequest) {
        SubjectAccessArchive archive = subjectAccess.archiveOf(principal.userId(), principal.requireWorkspaceId(),
                personId, dataRequests.of(requestReference, requestReceivedOn), httpRequest);
        String fileName = "uncava-subject-access-" + ZipArchiveWriter.slugOf(archive.personName(), "person") + "-"
                + archive.exportedAt().atOffset(ZoneOffset.UTC).toLocalDate() + ".zip";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fileName, StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(out -> subjectAccess.write(archive, out));
    }
}
