package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.DocumentCapabilities;
import app.lightmove.api.publicapi.capability.DocumentFile;
import app.lightmove.api.publicapi.dto.PublicDocuments;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.service.PublicApiReadAudit;
import app.lightmove.api.publicapi.service.PublicIdempotency;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

/** The documents on a position's executives: thin over {@link DocumentCapabilities}, which holds every check. */
@RestController
@RequestMapping("/api/v1/public/projects")
@RequiredArgsConstructor
@Tag(name = "Documents", description = "CVs and other documents filed on a position's executives")
@ApiResponse(responseCode = "400", description = "The file is empty, too large or of a type Uncava does not keep, or "
        + "the category is not one of its values (VALIDATION_FAILED)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks the scope (API_KEY_SCOPE_MISSING), the workspace "
        + "does not allow changes through keys (EXTERNAL_WRITES_DISABLED), or the caller may not work the position "
        + "(FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position, executive, document or file in the key's "
        + "workspace (NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicDocumentsController {

    private static final String DOCUMENTS = "/{projectId}/candidates/{candidateId}/documents";

    private final DocumentCapabilities documents;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;
    private final PublicIdempotency idempotency;

    @GetMapping(path = DOCUMENTS, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listDocuments", summary = "List an executive's documents",
            description = "Needs `documents:read`. Every document on the person, each with its files, newest first.")
    @ApiResponse(responseCode = "200", description = "The documents")
    public PublicDocuments list(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                @Parameter(description = "The executive's id within the position")
                                @PathVariable UUID candidateId,
                                HttpServletRequest request) {
        PublicDocuments found = documents.list(callers.of(key, request), projectId, candidateId);
        audit.record(key, projectId, request, found.documents().size());
        return found;
    }

    @GetMapping(DOCUMENTS + "/{documentId}/versions/{versionId}/content")
    @Operation(operationId = "downloadDocument", summary = "Download one file of a document",
            description = "Needs `documents:read`. Always an attachment, never shown inline; each download is "
                    + "audited as a document leaving Uncava.")
    @ApiResponse(responseCode = "200", description = "The file's bytes",
            content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE))
    public ResponseEntity<Resource> download(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                             @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                             @Parameter(description = "The executive's id within the position")
                                             @PathVariable UUID candidateId,
                                             @Parameter(description = "The document's id") @PathVariable UUID documentId,
                                             @Parameter(description = "The file's id") @PathVariable UUID versionId,
                                             HttpServletRequest request) {
        DocumentFile file = documents.download(callers.of(key, request), projectId, candidateId, documentId,
                versionId, request);
        audit.record(key, projectId, request, 1);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(file.file().sizeBytes())
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.file().fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(file.content()));
    }

    @PostMapping(path = DOCUMENTS, consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadDocument", summary = "File a document on an executive",
            description = "Needs `documents:write`. A multipart `file`, under the drawer's size and type rules; a "
                    + "file named like one already on the person becomes that document's next version. `category` "
                    + "is guessed from the name when omitted. Send an `Idempotency-Key` so a retry files nothing twice.")
    @ApiResponse(responseCode = "201", description = "What the upload became",
            headers = @Header(name = PublicWritesController.REPLAYED,
                    description = "true when answered from an earlier request's key"))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> upload(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The executive's id within the position") @PathVariable UUID candidateId,
            @Parameter(description = "1 to 255 printable characters naming this upload, such as a UUID")
            @RequestHeader(name = PublicWritesController.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "cv, cover_letter, reference, certificate, assessment or other")
            @RequestParam(required = false) String category,
            HttpServletRequest request) {
        PublicIdempotency.Answer answer = idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + request.getRequestURI(), new UploadFingerprint(file.getOriginalFilename(), category,
                        sha256Of(file)), HttpStatus.CREATED.value(),
                () -> documents.upload(callers.of(key, request), projectId, candidateId, file, category, request));
        return ResponseEntity.status(answer.status())
                .contentType(MediaType.APPLICATION_JSON)
                .header(PublicWritesController.REPLAYED, String.valueOf(answer.replayed()))
                .body(answer.body());
    }

    /** What makes two uploads the same: the name, the category and the bytes. */
    private record UploadFingerprint(String fileName, String category, String contentSha256) {}

    private static String sha256Of(MultipartFile file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.getBytes()));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
