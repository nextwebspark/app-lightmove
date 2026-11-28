package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CandidateCapabilities;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.CompanyCapabilities;
import app.lightmove.api.publicapi.capability.IfMatch;
import app.lightmove.api.publicapi.capability.ProjectCapabilities;
import app.lightmove.api.publicapi.capability.Versioned;
import app.lightmove.api.publicapi.dto.PublicCandidate;
import app.lightmove.api.publicapi.dto.PublicCompany;
import app.lightmove.api.publicapi.dto.PublicNewCandidate;
import app.lightmove.api.publicapi.dto.PublicNewCompanies;
import app.lightmove.api.publicapi.dto.PublicNewProject;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.dto.PublicProject;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.dto.PublicStatusChange;
import app.lightmove.api.publicapi.dto.PublicTargetDate;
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
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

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

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    private final CandidateCapabilities candidates;
    private final ProjectCapabilities projects;
    private final PublicIdempotency idempotency;
    private final CompanyCapabilities companies;
    private final CapabilityCallers callers;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Projects")
    @Operation(operationId = "createProject", summary = "Open a position",
            description = "Needs `projects:write` and the right to open positions. Its client is one the workspace "
                    + "holds (`clientId`) or a new one named here (`newClientName`), never both. Whoever opens it "
                    + "becomes its lead; a workspace key opens one only for a member, named with "
                    + "`Uncava-On-Behalf-Of`, who then leads it. Send an `Idempotency-Key` so a retry opens one.")
    @ApiResponse(responseCode = "201", description = "The position as opened",
            headers = {@Header(name = HttpHeaders.LOCATION, description = "The position's route"),
                    @Header(name = REPLAYED, description = "true when answered from an earlier request's key")})
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> createProject(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "1 to 255 printable characters naming this create, such as a UUID")
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody PublicNewProject project,
            HttpServletRequest request) {
        PublicIdempotency.Answer answer = idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + request.getRequestURI(), project, HttpStatus.CREATED.value(),
                () -> projects.create(callers.of(key, request), project, request));
        return ResponseEntity.status(answer.status())
                .location(URI.create(request.getRequestURI() + "/" + answer.body().get("id").asText()))
                .header(REPLAYED, String.valueOf(answer.replayed()))
                .body(answer.body());
    }

    @PutMapping(path = "/{projectId}/target-date", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Projects")
    @Operation(operationId = "setProjectTargetDate", summary = "Set a position's target date",
            description = "Needs `projects:write` and the right to edit the position, as its team's own do. A "
                    + "workspace key names who it acts for with `Uncava-On-Behalf-Of`.")
    @ApiResponse(responseCode = "200", description = "The position as it now stands")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public PublicProject setTargetDate(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @RequestBody PublicTargetDate change,
            HttpServletRequest request) {
        return projects.setTargetDate(callers.of(key, request), projectId, change, request);
    }

    @PostMapping(path = "/{projectId}/candidates", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Candidates")
    @Operation(operationId = "addCandidate", summary = "Add an executive to a position",
            description = "Needs `candidates:write`. Adds them as the Add form does, refusing the same duplicates "
                    + "and suppressed people. Send an `Idempotency-Key` (a UUID you make) so a retry after a dropped "
                    + "answer adds no one twice: the same key and body within 24 hours answers the first result, with "
                    + "`Idempotent-Replayed: true`.")
    @ApiResponse(responseCode = "201", description = "The executive as added",
            headers = {@Header(name = HttpHeaders.LOCATION, description = "The executive's route"),
                    @Header(name = HttpHeaders.ETAG, description = "The executive's version"),
                    @Header(name = REPLAYED, description = "true when answered from an earlier request's key")})
    @ApiResponse(responseCode = "409", description = "That person is already on the position, or a request with this "
            + "Idempotency-Key is still running (IDEMPOTENCY_IN_PROGRESS)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
    @ApiResponse(responseCode = "422", description = "This Idempotency-Key was used for a different request "
            + "(IDEMPOTENCY_KEY_REUSED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> addCandidate(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "1 to 255 printable characters naming this create, such as a UUID")
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody PublicNewCandidate candidate,
            HttpServletRequest request) {
        PublicIdempotency.Answer answer = idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + request.getRequestURI(), candidate, HttpStatus.CREATED.value(),
                () -> candidates.add(callers.of(key, request), projectId, candidate, request));
        JsonNode added = answer.body().get("value");
        return ResponseEntity.status(answer.status())
                .location(URI.create(request.getRequestURI() + "/" + added.get("id").asText()))
                .eTag("\"" + answer.body().get("version").asLong() + "\"")
                .header(REPLAYED, String.valueOf(answer.replayed()))
                .body(added);
    }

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

    @PostMapping(path = "/{projectId}/companies", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Tag(name = "Companies")
    @Operation(operationId = "addCompanies", summary = "Add market companies to a position",
            description = "Needs `companies:write`. Files up to 100 companies from the market search at one stage, "
                    + "as ticking them on Strategy does. One the position already holds, one gone from the market "
                    + "and one the workspace put off-limits are skipped and counted, never refiled. Send an "
                    + "`Idempotency-Key` so a retry files nothing twice.")
    @ApiResponse(responseCode = "201", description = "How many were added and skipped",
            headers = @Header(name = REPLAYED, description = "true when answered from an earlier request's key"))
    @ApiResponse(responseCode = "409", description = "A request with this Idempotency-Key is still running "
            + "(IDEMPOTENCY_IN_PROGRESS)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
    @ApiResponse(responseCode = "422", description = "This Idempotency-Key was used for a different request "
            + "(IDEMPOTENCY_KEY_REUSED)",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = "A workspace key only: the user id of an active staff member this change is made for. "
                    + "It is checked against their own access and recorded as theirs; it never widens the key's.",
            schema = @Schema(type = "string", format = "uuid"))
    public ResponseEntity<JsonNode> addCompanies(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "1 to 255 printable characters naming this add, such as a UUID")
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody PublicNewCompanies request,
            HttpServletRequest httpRequest) {
        PublicIdempotency.Answer answer = idempotency.once(key.workspaceId(), key.keyId(), idempotencyKey,
                "POST " + httpRequest.getRequestURI(), request, HttpStatus.CREATED.value(),
                () -> companies.add(callers.of(key, httpRequest), projectId, request, httpRequest));
        return ResponseEntity.status(answer.status())
                .header(REPLAYED, String.valueOf(answer.replayed()))
                .body(answer.body());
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