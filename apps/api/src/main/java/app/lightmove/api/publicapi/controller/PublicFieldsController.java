package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.service.PublicApiReadAudit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import app.lightmove.api.publicapi.capability.FieldCapabilities;
import app.lightmove.api.publicapi.dto.PublicColumns;
import app.lightmove.api.publicapi.dto.PublicFieldValues;
import app.lightmove.api.publicapi.dto.PublicFieldsSet;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** A position's own columns: thin over {@link FieldCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public/projects", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Columns", description = "A position's own columns, and setting their values")
@ApiResponse(responseCode = "400", description = "A key the position does not define, or a value its column's type "
        + "refuses (VALIDATION_FAILED), or the body names a field this route does not take",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks the scope (API_KEY_SCOPE_MISSING), the workspace "
        + "does not allow changes through keys (EXTERNAL_WRITES_DISABLED), or the caller may not work the position "
        + "(FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position, company or executive in the key's workspace "
        + "(NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicFieldsController {

    private static final String ON_BEHALF_OF_DESCRIPTION = "A workspace key only: the user id of an active staff "
            + "member this change is made for. It is checked against their own access and recorded as theirs; it "
            + "never widens the key's.";

    private final FieldCapabilities fields;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;

    @GetMapping("/{projectId}/columns")
    @Operation(operationId = "listColumns", summary = "List a position's own columns",
            description = "Needs `projects:read`. The keys a company's or an executive's value is set under, "
                    + "with each one's type.")
    @ApiResponse(responseCode = "200", description = "The position's columns")
    public PublicColumns columns(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                 @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                 HttpServletRequest request) {
        PublicColumns found = fields.list(callers.of(key, request), projectId);
        audit.record(key, projectId, request, found.columns().size());
        return found;
    }

    @PutMapping(path = "/{projectId}/candidates/{candidateId}/fields", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "setCandidateFields", summary = "Set an executive's column values",
            description = "Needs `candidates:write`. Sets the named columns and keeps every other; an empty string "
                    + "or null clears one. Answers which keys were set and cleared, never the values.")
    @ApiResponse(responseCode = "200", description = "What was set and cleared")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public PublicFieldsSet setCandidateFields(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                              @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                              @Parameter(description = "The executive's id within the position")
                                              @PathVariable UUID candidateId,
                                              @RequestBody PublicFieldValues values,
                                              HttpServletRequest request) {
        return fields.setCandidateFields(callers.of(key, request), projectId, candidateId, values, request);
    }

    @PutMapping(path = "/{projectId}/companies/{companyId}/fields", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "setCompanyFields", summary = "Set a company's column values",
            description = "Needs `companies:write`. Sets the named columns and keeps every other; an empty string "
                    + "or null clears one. Answers which keys were set and cleared, never the values.")
    @ApiResponse(responseCode = "200", description = "What was set and cleared")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public PublicFieldsSet setCompanyFields(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                            @Parameter(description = "The position's id") @PathVariable UUID projectId,
                                            @Parameter(description = "The company's id within the position")
                                            @PathVariable UUID companyId,
                                            @RequestBody PublicFieldValues values,
                                            HttpServletRequest request) {
        return fields.setCompanyFields(callers.of(key, request), projectId, companyId, values, request);
    }
}
