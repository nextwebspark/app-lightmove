package app.lightmove.api.publicapi.controller;

import app.lightmove.api.core.security.apikey.ApiKeyPrincipal;
import app.lightmove.api.publicapi.capability.CapabilityCallers;
import app.lightmove.api.publicapi.capability.WebhookSubscriptionCapabilities;
import app.lightmove.api.publicapi.dto.PublicNewWebhookSubscription;
import app.lightmove.api.publicapi.dto.PublicProblem;
import app.lightmove.api.publicapi.dto.PublicWebhookSubscription;
import app.lightmove.api.publicapi.dto.PublicWebhookSubscriptionCreated;
import app.lightmove.api.publicapi.dto.PublicWebhookSubscriptions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A key's own webhook subscriptions: thin over {@link WebhookSubscriptionCapabilities}, which holds every check. */
@RestController
@RequestMapping(path = "/api/v1/public/webhook-subscriptions", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "Webhook subscriptions", description = "An automation tool's own address for events, registered when its "
        + "workflow is switched on and removed when switched off")
@ApiResponse(responseCode = "400", description = "A parameter is malformed (VALIDATION_FAILED)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "401", description = "The key is missing, invalid, revoked or expired (API_KEY_INVALID)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "403", description = "The key lacks `webhooks:subscribe`, or the scope an event type is "
        + "read under (API_KEY_SCOPE_MISSING)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
@ApiResponse(responseCode = "429", description = "Too many requests (RATE_LIMITED); wait for Retry-After seconds",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = PublicProblem.class)))
public class PublicWebhookSubscriptionsController {

    private static final String PATH = "/api/v1/public/webhook-subscriptions/";

    private final WebhookSubscriptionCapabilities subscriptions;
    private final CapabilityCallers callers;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "createWebhookSubscription", summary = "Send events to an address",
            description = """
                    Needs `webhooks:subscribe`, and each event type the scope its record is read under: \
                    `projects:read` for `position.created`, `candidates:read` for `candidate.*`, `companies:read` \
                    for `company.stage_changed`. A personal key's address hears the positions its owner works, \
                    checked as each event is queued; a workspace key's every position. Messages are signed as \
                    Standard Webhooks with the `secret` answered here, once. Up to 25 per key; an address that \
                    answers `410 Gone` is removed, and every one goes with its key.""")
    @ApiResponse(responseCode = "201", description = "The subscription and its signing secret",
            headers = @Header(name = "Location", description = "The subscription's own address"))
    @ApiResponse(responseCode = "400", description = "Not an https:// address, or not an event type (VALIDATION_FAILED)",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = PublicProblem.class)))
    @ApiResponse(responseCode = "404", description = "No such position the key works (NOT_FOUND)",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = PublicProblem.class)))
    @ApiResponse(responseCode = "409", description = "The key has 25 already (WEBHOOK_SUBSCRIPTION_LIMIT_REACHED)",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = PublicProblem.class)))
    public ResponseEntity<PublicWebhookSubscriptionCreated> create(
            @Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
            @RequestBody PublicNewWebhookSubscription subscription,
            HttpServletRequest request) {
        PublicWebhookSubscriptionCreated created = subscriptions.subscribe(callers.of(key, request), subscription);
        return ResponseEntity.created(URI.create(PATH + created.id())).body(created);
    }

    @GetMapping
    @Operation(operationId = "listWebhookSubscriptions", summary = "List this key's subscriptions",
            description = "Needs `webhooks:subscribe`. Only the calling key's own, never another's.")
    @ApiResponse(responseCode = "200", description = "The subscriptions")
    public PublicWebhookSubscriptions list(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                           HttpServletRequest request) {
        return subscriptions.list(callers.of(key, request));
    }

    @GetMapping("/{subscriptionId}")
    @Operation(operationId = "getWebhookSubscription", summary = "Read one subscription",
            description = "Needs `webhooks:subscribe`. `404` once it is gone: a tool asking whether its address is "
                    + "still registered subscribes again.")
    @ApiResponse(responseCode = "200", description = "The subscription")
    @ApiResponse(responseCode = "404", description = "Not one of this key's subscriptions (NOT_FOUND)",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = PublicProblem.class)))
    public PublicWebhookSubscription get(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                         @Parameter(description = "The subscription's id") @PathVariable
                                         UUID subscriptionId,
                                         HttpServletRequest request) {
        return subscriptions.get(callers.of(key, request), subscriptionId);
    }

    @DeleteMapping("/{subscriptionId}")
    @Operation(operationId = "deleteWebhookSubscription", summary = "Stop sending events to an address",
            description = "Needs `webhooks:subscribe`. Deliveries still waiting are dropped. A `404` means it is "
                    + "already gone: treat it as done.")
    @ApiResponse(responseCode = "204", description = "Removed")
    @ApiResponse(responseCode = "404", description = "Not one of this key's subscriptions (NOT_FOUND)",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = PublicProblem.class)))
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal ApiKeyPrincipal key,
                                       @Parameter(description = "The subscription's id") @PathVariable
                                       UUID subscriptionId,
                                       HttpServletRequest request) {
        subscriptions.unsubscribe(callers.of(key, request), subscriptionId);
        return ResponseEntity.noContent().build();
    }
}
