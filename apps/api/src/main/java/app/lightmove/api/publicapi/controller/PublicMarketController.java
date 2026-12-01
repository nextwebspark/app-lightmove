package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.CompanyCapabilities;
import app.lightmove.api.publicapi.dto.PublicMarketCompanies;
import app.lightmove.api.publicapi.dto.PublicProblem;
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

/** The market a position draws its companies from, searched for that position. */
@RestController
@RequestMapping(path = "/api/v1/public/projects", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@ApiResponse(responseCode = "400", description = "The query is too long (VALIDATION_FAILED)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks `companies:read` (API_KEY_SCOPE_MISSING), or its "
        + "owner has no seat on the position (FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position in the key's workspace (NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicMarketController {

    private final CompanyCapabilities companies;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;

    @GetMapping("/{projectId}/market/companies")
    @Tag(name = "Companies")
    @Operation(operationId = "searchMarketCompanies", summary = "Search the market for a position's companies",
            description = "Needs `companies:read`. The companies of the market (the universe a position draws "
                    + "from) whose name matches, best match first, each with the stage this position already holds "
                    + "it at, or null. Pass a company's `apolloAccountId` to the add route to file it.")
    @ApiResponse(responseCode = "200", description = "The matching companies")
    public PublicMarketCompanies search(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @Parameter(description = "The position's id") @PathVariable UUID projectId,
            @Parameter(description = "At least two characters of the company's name", example = "ACWA")
            @RequestParam(name = "q") String query,
            @Parameter(description = "How many to answer", schema = @Schema(type = "integer", minimum = "1",
                    maximum = "25", defaultValue = "10"))
            @RequestParam(required = false) Integer limit,
            HttpServletRequest request) {
        PublicMarketCompanies found = companies.searchMarket(callers.of(key, request), projectId, query, limit);
        audit.record(key, projectId, request, found.companies().size());
        return found;
    }
}
