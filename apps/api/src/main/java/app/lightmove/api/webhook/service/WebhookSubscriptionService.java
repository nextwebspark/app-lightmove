package app.lightmove.api.webhook.service;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.webhook.constant.WebhookEventType;
import app.lightmove.api.webhook.model.IssuedWebhookSubscription;
import app.lightmove.api.webhook.model.WebhookEndpoint;
import app.lightmove.api.webhook.model.WebhookSubscription;
import app.lightmove.api.webhook.repository.WebhookEndpointRepository;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An API key's own webhook subscriptions (V290), for an automation tool that registers its address when a workflow
 * is switched on and removes it when switched off. A key reaches only its own; each event type must be one its
 * scopes read, and a position one it works. Delivery is the admin's endpoints' own machinery.
 */
@Service
@RequiredArgsConstructor
public class WebhookSubscriptionService {

    static final int MAX_PER_KEY = 25;

    private final WebhookEndpointRepository endpoints;
    private final WebhookEndpointService endpointRules;
    private final IntegrationEventReach reach;
    private final AuditService audit;

    @Transactional
    public IssuedWebhookSubscription subscribe(CapabilityCaller caller, String url, List<String> events,
                                               @Nullable UUID positionId) {
        URI target = WebhookEndpointService.requireHttps(url);
        List<String> types = WebhookEndpointService.requireEvents(events);
        for (String type : types) {
            WebhookEventType eventType = WebhookEventType.ofValue(type).orElseThrow();
            if (!caller.holds(eventType.readScope())) {
                throw ApiException.withProperty(ErrorCode.API_KEY_SCOPE_MISSING, "requiredScope",
                        eventType.readScope().value());
            }
        }
        if (positionId != null && !reach.hears(caller.readerUserId(), caller.workspaceId(), positionId)) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        if (endpoints.countByApiKeyId(caller.credentialId()) >= MAX_PER_KEY) {
            throw ApiException.of(ErrorCode.WEBHOOK_SUBSCRIPTION_LIMIT_REACHED);
        }
        String secret = WebhookSigner.newSecret();
        WebhookEndpoint endpoint = endpoints.save(WebhookEndpoint.subscribed(caller.workspaceId(),
                caller.credentialId(), target.toString(), types, positionId,
                endpointRules.encrypt(caller.workspaceId(), secret), caller.actorUserId()));
        record(ProjectEventType.WEBHOOK_ENDPOINT_CREATED, caller, endpoint);
        return new IssuedWebhookSubscription(WebhookSubscription.of(endpoint), secret);
    }

    @Transactional(readOnly = true)
    public WebhookSubscription get(CapabilityCaller caller, UUID subscriptionId) {
        return WebhookSubscription.of(require(caller, subscriptionId));
    }

    @Transactional(readOnly = true)
    public List<WebhookSubscription> list(CapabilityCaller caller) {
        return endpoints.findByApiKeyIdOrderByCreatedAtAsc(caller.credentialId()).stream()
                .map(WebhookSubscription::of).toList();
    }

    @Transactional
    public void unsubscribe(CapabilityCaller caller, UUID subscriptionId) {
        WebhookEndpoint endpoint = require(caller, subscriptionId);
        record(ProjectEventType.WEBHOOK_ENDPOINT_DELETED, caller, endpoint);
        endpoints.delete(endpoint);
    }

    private WebhookEndpoint require(CapabilityCaller caller, UUID subscriptionId) {
        return endpoints.findByIdAndApiKeyId(subscriptionId, caller.credentialId())
                .filter(endpoint -> endpoint.getWorkspaceId().equals(caller.workspaceId()))
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    private void record(ProjectEventType type, CapabilityCaller caller, WebhookEndpoint endpoint) {
        // The host alone: a webhook's path often carries the receiver's own token.
        audit.event(type).actor(caller.actorUserId()).workspace(endpoint.getWorkspaceId())
                .origin(caller.ipAddress(), caller.userAgent())
                .detail("endpointId", endpoint.getId().toString())
                .detail("host", URI.create(endpoint.getUrl()).getHost())
                .detail("keyId", caller.credentialId().toString())
                .record();
    }
}
