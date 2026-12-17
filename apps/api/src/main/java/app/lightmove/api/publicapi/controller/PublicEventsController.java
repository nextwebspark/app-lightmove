package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.EventCapabilities;
import app.lightmove.api.publicapi.dto.PublicEvents;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.service.PublicApiReadAudit;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The event feed: thin over {@link EventCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Events", description = "What changed on the workspace's positions, for a tool that polls")
@ApiResponse(responseCode = "400", description = "A parameter is not one of its values (VALIDATION_FAILED)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403",
        description = "The key lacks `projects:read`, or the scope an asked type is read under (API_KEY_SCOPE_MISSING)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicEventsController {

    private final EventCapabilities events;
    private final CapabilityCallers callers;
    private final PublicApiReadAudit audit;

    @GetMapping("/events")
    @Operation(operationId = "listEvents", summary = "List what changed",
            description = """
                    Needs `projects:read`, and each type the scope its record is read under: `candidates:read` for \
                    `candidate.*`, `companies:read` for `company.stage_changed`. The same envelopes a webhook \
                    delivers, kept 30 days. A personal key hears the positions its owner works; a workspace key \
                    every position. To poll, ask `order=oldest` from a little before the last `occurredAt` you \
                    saw and drop the ids you have: two changes committing together may land out of order.""")
    @ApiResponse(responseCode = "200", description = "The events")
    public PublicEvents list(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                             @Parameter(description = "Event types, comma separated; every type the key reads "
                                     + "when left out", example = "candidate.status_changed")
                             @RequestParam(name = "types", required = false) List<String> types,
                             @Parameter(description = "Only this position's events")
                             @RequestParam(name = "positionId", required = false) UUID positionId,
                             @Parameter(description = "Only events at or after this instant (ISO 8601)")
                             @RequestParam(name = "since", required = false)
                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant since,
                             @Parameter(description = "newest (the default) or oldest first")
                             @RequestParam(name = "order", required = false) String order,
                             @Parameter(description = "How many, 1 to 100; 25 when left out")
                             @RequestParam(name = "limit", required = false) Integer limit,
                             HttpServletRequest request) {
        PublicEvents found = events.list(callers.of(key, request), types, positionId, since, order, limit);
        audit.record(key, positionId, request, found.events().size());
        return found;
    }
}
