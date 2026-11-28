package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.HandoffCapabilities;
import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.publicapi.dto.PublicHandoff;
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
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Links into Uncava for what the API does not do: thin over {@link HandoffCapabilities}. */
@RestController
@RequestMapping(path = "/api/v1/public/projects", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Links", description = "Where in Uncava a person does what the API does not, such as sending an email")
@ApiResponse(responseCode = "400", description = "The action is not one of the list, or it needs a record that "
        + "was not named (VALIDATION_FAILED)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks the scope (API_KEY_SCOPE_MISSING) or the caller "
        + "may not open the position (FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such position, executive or company in the key's workspace "
        + "(NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicLinksController {

    private final HandoffCapabilities handoffs;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;

    @GetMapping("/{projectId}/links")
    @Operation(operationId = "getLink", summary = "Get a link to do something in Uncava",
            description = "Needs `projects:read`. For what the API does not do (sending an email, booking a call, "
                    + "finding contact details, removing an executive over MCP, an import that enriches), the "
                    + "address of the screen where a person does it. The link carries no token: whoever opens it "
                    + "signs in as themselves, and the screen's own permissions apply.")
    @ApiResponse(responseCode = "200", description = "The link")
    public PublicHandoff link(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                              @Parameter(description = "The position's id") @PathVariable UUID projectId,
                              @Parameter(description = "What the link is for, one of: " + HandoffAction.TOKENS,
                                      schema = @Schema(allowableValues = {"open_position", "open_executive",
                                              "open_company", "send_email", "book_meeting", "find_contact",
                                              "remove_executive", "enrol_in_sequence", "import_spreadsheet"}))
                              @RequestParam String action,
                              @Parameter(description = "The executive's id within the position, for an action on "
                                      + "an executive") @RequestParam(required = false) @Nullable UUID candidateId,
                              @Parameter(description = "The company's id within the position, for open_company")
                              @RequestParam(required = false) @Nullable UUID companyId,
                              HttpServletRequest request) {
        PublicHandoff link = handoffs.link(callers.of(key, request), projectId, action, candidateId, companyId);
        audit.record(key, projectId, request, 1);
        return link;
    }

}
