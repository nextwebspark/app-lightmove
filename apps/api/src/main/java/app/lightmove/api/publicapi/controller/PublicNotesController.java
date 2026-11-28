package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.NoteCapabilities;
import app.lightmove.api.publicapi.dto.PublicNewNote;
import app.lightmove.api.publicapi.dto.PublicNotes;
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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** The notes on a position's companies and executives: thin over {@link NoteCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public/projects", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Notes", description = "What the team keeps on a position's companies and executives")
@ApiResponse(responseCode = "400", description = "A field is missing, too long or not one of its values "
        + "(VALIDATION_FAILED), a workspace key named no member to write as (API_KEY_ON_BEHALF_OF_REQUIRED), or the "
        + "body names a field this route does not take",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks a scope (API_KEY_SCOPE_MISSING), the workspace does "
        + "not allow changes through keys (EXTERNAL_WRITES_DISABLED), or the caller may not work the position "
        + "(FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position, company or executive in the key's workspace "
        + "(NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicNotesController {

    private static final String ON_BEHALF_OF_DESCRIPTION = "A workspace key only, and required to add a note: the "
            + "user id of an active staff member the note is written as. It is checked against their own access and "
            + "recorded as theirs; it never widens the key's.";

    private final NoteCapabilities notes;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;
    private final PublicIdempotency idempotency;

    @GetMapping("/{projectId}/companies/{companyId}/notes")
    @Operation(operationId = "listCompanyNotes", summary = "List a company's notes",
            description = "Needs `notes:read` and `companies:read`. Pinned first, then newest first.")
    @ApiResponse(responseCode = "200", description = "The company's notes")
    public PublicNotes companyNotes(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                    @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                    @Parameter(description = "The company's id within the position")
                                    @PathVariable UUID companyId,
                                    HttpServletRequest request) {
        PublicNotes found = notes.companyNotes(callers.of(key, request), projectId, companyId);
        audit.record(key, projectId, request, found.notes().size());
        return found;
    }

    @PostMapping(path = "/{projectId}/companies/{companyId}/notes", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "addCompanyNote", summary = "Add a note on a company",
            description = "Needs `notes:write`. Written as the key's owner, or the member a "
                    + "workspace key names. Send an `Idempotency-Key` so a retry adds nothing twice.")
    @ApiResponse(responseCode = "201", description = "The note as added",
            headers = @Header(name = PublicWritesController.REPLAYED,
                    description = "true when answered from an earlier request's key"))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> addCompanyNote(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The company's id within the position") @PathVariable UUID companyId,
            @Parameter(description = "1 to 255 printable characters naming this add, such as a UUID")
            @RequestHeader(name = PublicWritesController.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody PublicNewNote note,
            HttpServletRequest request) {
        return answered(idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + request.getRequestURI(), note, HttpStatus.CREATED.value(),
                () -> notes.addCompanyNote(callers.of(key, request), projectId, companyId, note, request)));
    }

    @GetMapping("/{projectId}/candidates/{candidateId}/notes")
    @Operation(operationId = "listCandidateNotes", summary = "List an executive's notes",
            description = "Needs `notes:read` and `candidates:read`. The notes about them on this position and on "
                    + "every position, pinned first, then newest first.")
    @ApiResponse(responseCode = "200", description = "The executive's notes")
    public PublicNotes candidateNotes(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                      @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                      @Parameter(description = "The executive's id within the position")
                                      @PathVariable UUID candidateId,
                                      HttpServletRequest request) {
        PublicNotes found = notes.candidateNotes(callers.of(key, request), projectId, candidateId);
        audit.record(key, projectId, request, found.notes().size());
        return found;
    }

    @PostMapping(path = "/{projectId}/candidates/{candidateId}/notes", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "addCandidateNote", summary = "Add a note on an executive",
            description = "Needs `notes:write`. About this position, or about them on every "
                    + "position with `forAllPositions`. Written as the key's owner, or the member a workspace key "
                    + "names. A mention written as the composer writes it, `@[Name](user:<id>)`, tells that teammate, as "
                    + "on screen. Send an `Idempotency-Key` so a retry adds nothing twice.")
    @ApiResponse(responseCode = "201", description = "The note as added",
            headers = @Header(name = PublicWritesController.REPLAYED,
                    description = "true when answered from an earlier request's key"))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> addCandidateNote(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The executive's id within the position") @PathVariable UUID candidateId,
            @Parameter(description = "1 to 255 printable characters naming this add, such as a UUID")
            @RequestHeader(name = PublicWritesController.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody PublicNewNote note,
            HttpServletRequest request) {
        return answered(idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + request.getRequestURI(), note, HttpStatus.CREATED.value(),
                () -> notes.addCandidateNote(callers.of(key, request), projectId, candidateId, note, request)));
    }

    private static ResponseEntity<JsonNode> answered(PublicIdempotency.Answer answer) {
        return ResponseEntity.status(answer.status())
                .header(PublicWritesController.REPLAYED, String.valueOf(answer.replayed()))
                .body(answer.body());
    }
}
