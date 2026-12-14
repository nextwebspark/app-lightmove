package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.LookupCapabilities;
import app.lightmove.api.publicapi.dto.PublicClients;
import app.lightmove.api.publicapi.dto.PublicMembers;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.dto.PublicStatuses;
import app.lightmove.api.publicapi.dto.PublicTeam;
import app.lightmove.api.publicapi.service.PublicApiReadAudit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The values a picker offers: thin over {@link LookupCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Lookups", description = "The values an integration offers in a picker instead of an id typed by hand")
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403",
        description = "The key lacks the scope (API_KEY_SCOPE_MISSING), or its owner has no seat on the position (FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicLookupsController {

    private final LookupCapabilities lookups;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;

    @GetMapping("/statuses")
    @Operation(operationId = "listStatuses", summary = "List the pipeline's statuses and the reasons for leaving it",
            description = "Needs `candidates:read`. A status change sends one of these keys, and the id of one of the "
                    + "reasons its status lists where that status takes the executive out of the process. Retired "
                    + "ones are listed and marked.")
    @ApiResponse(responseCode = "200", description = "The statuses and the reasons")
    public PublicStatuses statuses(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                   HttpServletRequest request) {
        PublicStatuses found = lookups.statuses(callers.of(key, request));
        audit.record(key, null, request, found.statuses().size() + found.reasons().size());
        return found;
    }

    @GetMapping("/members")
    @Operation(operationId = "listMembers", summary = "List the workspace's staff",
            description = "Needs `projects:read`. The people `Uncava-On-Behalf-Of` may name, by name; client "
                    + "representatives are left out.")
    @ApiResponse(responseCode = "200", description = "The members")
    public PublicMembers members(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                 HttpServletRequest request) {
        PublicMembers found = lookups.members(callers.of(key, request));
        audit.record(key, null, request, found.members().size());
        return found;
    }

    @GetMapping("/clients")
    @Operation(operationId = "listClients", summary = "List the client or business unit records",
            description = "Needs `projects:read`. The live records a new position may be opened under, by name; "
                    + "`q` keeps those whose name contains it, ignoring case.")
    @ApiResponse(responseCode = "200", description = "The records")
    public PublicClients clients(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                 @Parameter(description = "Text the name contains, ignoring case")
                                 @RequestParam(name = "q", required = false) String query,
                                 HttpServletRequest request) {
        PublicClients found = lookups.clients(callers.of(key, request), query);
        audit.record(key, null, request, found.clients().size());
        return found;
    }

    @GetMapping("/projects/{projectId}/team")
    @Operation(operationId = "listTeam", summary = "List a position's team",
            description = "Needs `projects:read`. The staff seated on the position, who a task may be planned for.")
    @ApiResponse(responseCode = "200", description = "The team")
    @ApiResponse(responseCode = "404", description = "No such position in the key's workspace (NOT_FOUND)",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = PublicProblem.class)))
    public PublicTeam team(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                           @Parameter(description = "The position's id") @PathVariable UUID projectId,
                           HttpServletRequest request) {
        PublicTeam found = lookups.team(callers.of(key, request), projectId);
        audit.record(key, projectId, request, found.team().size());
        return found;
    }
}
