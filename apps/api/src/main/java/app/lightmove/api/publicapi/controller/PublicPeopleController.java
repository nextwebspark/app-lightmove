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
import app.lightmove.api.publicapi.capability.PeopleCapabilities;
import app.lightmove.api.publicapi.dto.PublicPersonTags;
import app.lightmove.api.publicapi.dto.PublicTags;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;

/** The talent pool's tags: thin over {@link PeopleCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public/people", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "People", description = "The workspace's talent pool: the people behind every position's executives")
@ApiResponse(responseCode = "400", description = "A workspace key named no member to act for "
        + "(API_KEY_ON_BEHALF_OF_REQUIRED), or a tag that is retired (VALIDATION_FAILED)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks the scope (API_KEY_SCOPE_MISSING), the workspace "
        + "does not allow changes through keys (EXTERNAL_WRITES_DISABLED), or the caller may not manage the talent "
        + "pool (FORBIDDEN)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "404", description = "No such person or tag in the key's workspace (NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicPeopleController {

    private static final String ON_BEHALF_OF_DESCRIPTION = "A workspace key only, and required here: the user id of "
            + "an active staff member this is done for. It is checked against their own access and recorded as "
            + "theirs; it never widens the key's.";

    private final PeopleCapabilities people;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;

    @GetMapping("/tags")
    @Operation(operationId = "listTags", summary = "List the workspace's tags",
            description = "Needs `people:read`, and someone who may manage the talent pool. Retired tags are "
                    + "listed and marked: still held, never given again.")
    @ApiResponse(responseCode = "200", description = "The tags")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public PublicTags tags(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                           HttpServletRequest request) {
        PublicTags found = people.tags(callers.of(key, request));
        audit.record(key, null, request, found.tags().size());
        return found;
    }

    @PutMapping("/{personId}/tags/{tagId}")
    @Operation(operationId = "tagPerson", summary = "Tag a person",
            description = "Needs `people:write`. The person is an executive's `personId`. Tagging twice leaves "
                    + "one tag.")
    @ApiResponse(responseCode = "200", description = "The tags the person now holds")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public PublicPersonTags tag(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                @Parameter(description = "The person's id") @PathVariable UUID personId,
                                @Parameter(description = "The tag's id") @PathVariable UUID tagId,
                                HttpServletRequest request) {
        return people.tag(callers.of(key, request), personId, tagId, request);
    }

    @DeleteMapping("/{personId}/tags/{tagId}")
    @Operation(operationId = "untagPerson", summary = "Take a tag off a person",
            description = "Needs `people:write`. Untagging a person who does not hold the tag changes nothing.")
    @ApiResponse(responseCode = "200", description = "The tags the person now holds")
    @Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
            description = ON_BEHALF_OF_DESCRIPTION, schema = @Schema(type = "string", format = "uuid"))
    public PublicPersonTags untag(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                  @Parameter(description = "The person's id") @PathVariable UUID personId,
                                  @Parameter(description = "The tag's id") @PathVariable UUID tagId,
                                  HttpServletRequest request) {
        return people.untag(callers.of(key, request), personId, tagId, request);
    }
}
