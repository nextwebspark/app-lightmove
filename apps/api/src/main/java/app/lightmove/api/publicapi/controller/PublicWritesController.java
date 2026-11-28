package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CandidateCapabilities;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.CompanyCapabilities;
import app.lightmove.api.publicapi.capability.IfMatch;
import app.lightmove.api.publicapi.capability.Versioned;
import app.lightmove.api.publicapi.dto.PublicCandidate;
import app.lightmove.api.publicapi.dto.PublicCompany;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.dto.PublicStatusChange;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public API's writes: thin over the capabilities, which hold every check, so this class only reads HTTP in and
 * writes it out. Each route is a 404 until the deployment turns writes on.
 */
@RestController
@RequestMapping(path = "/api/v1/public/projects", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@ApiResponse(responseCode = "400", description = "A field is missing, out of range or not one of its values "
        + "(VALIDATION_FAILED), or the body names a field this route does not take",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks the write scope (API_KEY_SCOPE_MISSING), the "
        + "workspace does not allow changes through keys (EXTERNAL_WRITES_DISABLED), or the key's owner may not "
        + "change this position (FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position or record in the key's workspace (NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicWritesController {

    private final CandidateCapabilities candidates;
    private final CompanyCapabilities companies;
    private final CapabilityCallers callers;

    @PutMapping(path = "/{projectId}/candidates/{candidateId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Candidates")
    @Operation(operationId = "changeCandidateStatus", summary = "Change an executive's status",
            description = "Needs `candidates:write`. Moves the executive to a status of the workspace's pipeline, "
                    + "with a reason and note where that status asks for them, exactly as the status pill does.")
    @ApiResponse(responseCode = "200", description = "The executive as they now stand",
            headers = @Header(name = HttpHeaders.ETAG, description = "The executive's new version"))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<PublicCandidate> changeStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The executive's id within the position") @PathVariable UUID candidateId,
            @RequestBody PublicStatusChange change,
            HttpServletRequest request) {
        return versioned(candidates.changeStatus(callers.of(key, request), projectId, candidateId, change, request));
    }

    @PutMapping(path = "/{projectId}/candidates/{candidateId}/stage", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Candidates")
    @Operation(operationId = "moveCandidateStage", summary = "Move an executive to another stage",
            description = "Needs `candidates:write`. Moves this executive alone; their company and its other "
                    + "executives stay where they are.")
    @ApiResponse(responseCode = "200", description = "The executive at their new stage",
            headers = @Header(name = HttpHeaders.ETAG, description = "The executive's new version"))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<PublicCandidate> moveCandidateStage(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The executive's id within the position") @PathVariable UUID candidateId,
            @RequestBody PublicStageChange change,
            HttpServletRequest request) {
        return versioned(candidates.moveStage(callers.of(key, request), projectId, candidateId, change, request));
    }

    @DeleteMapping("/{projectId}/candidates/{candidateId}")
    @Tag(name = "Candidates")
    @Operation(operationId = "removeCandidate", summary = "Remove an executive from a position",
            description = "Needs `candidates:write`, and `If-Match` carrying the `ETag` you last read, so a removal "
                    + "named from a stale view is refused. Removes this position's research on the person; their "
                    + "company and their place on other positions stay.")
    @ApiResponse(responseCode = "204", description = "Removed")
    @ApiResponse(responseCode = "412", description = "The executive changed since that ETag (PRECONDITION_FAILED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
    @ApiResponse(responseCode = "428", description = "No If-Match was sent (PRECONDITION_REQUIRED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<Void> removeCandidate(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The executive's id within the position") @PathVariable UUID candidateId,
            @Parameter(description = "The ETag of the executive as you last read them", required = true)
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            HttpServletRequest request) {
        candidates.remove(callers.of(key, request), projectId, candidateId, new IfMatch(ifMatch), request);
        return ResponseEntity.noContent().build();
    }

    @PutMapping(path = "/{projectId}/companies/{companyId}/stage", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Companies")
    @Operation(operationId = "moveCompanyStage", summary = "Move a company to another stage",
            description = "Needs `companies:write`. The executives still at the company's old stage move with it, "
                    + "as a drag on the Companies board does; anyone moved on their own stays put.")
    @ApiResponse(responseCode = "200", description = "The company at its new stage")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public PublicCompany moveCompanyStage(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "The company's id within the position") @PathVariable UUID companyId,
            @RequestBody PublicStageChange change,
            HttpServletRequest request) {
        return companies.moveStage(callers.of(key, request), projectId, companyId, change, request);
    }

    private static <T> ResponseEntity<T> versioned(Versioned<T> changed) {
        return ResponseEntity.ok().eTag(changed.etag()).body(changed.value());
    }
}
