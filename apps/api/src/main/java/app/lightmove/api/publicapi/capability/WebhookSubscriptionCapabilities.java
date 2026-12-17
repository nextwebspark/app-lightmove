package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.publicapi.dto.PublicNewWebhookSubscription;
import app.lightmove.api.publicapi.dto.PublicWebhookSubscription;
import app.lightmove.api.publicapi.dto.PublicWebhookSubscriptionCreated;
import app.lightmove.api.publicapi.dto.PublicWebhookSubscriptions;
import app.lightmove.api.webhook.service.WebhookSubscriptionService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

/**
 * A key's own webhook subscriptions. They change nothing in the workspace and send only what the key could already
 * read through {@code GET /events}, so they are reads behind {@code webhooks:subscribe}, not writes behind an admin's
 * switch; which events reach the address is decided per event, when it is queued.
 */
@Capabilities
@RequiredArgsConstructor
public class WebhookSubscriptionCapabilities {

    private final WebhookSubscriptionService subscriptions;

    @Capability(name = "webhooks.subscribe", scope = ApiKeyScope.WEBHOOKS_SUBSCRIBE,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicWebhookSubscriptionCreated subscribe(CapabilityCaller caller, PublicNewWebhookSubscription request) {
        return PublicWebhookSubscriptionCreated.of(subscriptions.subscribe(caller, request.url(), request.events(),
                request.positionId()));
    }

    @Capability(name = "webhooks.get_subscription", scope = ApiKeyScope.WEBHOOKS_SUBSCRIBE,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicWebhookSubscription get(CapabilityCaller caller, UUID subscriptionId) {
        return PublicWebhookSubscription.of(subscriptions.get(caller, subscriptionId));
    }

    @Capability(name = "webhooks.list_subscriptions", scope = ApiKeyScope.WEBHOOKS_SUBSCRIBE,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public PublicWebhookSubscriptions list(CapabilityCaller caller) {
        return new PublicWebhookSubscriptions(subscriptions.list(caller).stream()
                .map(PublicWebhookSubscription::of).toList());
    }

    @Capability(name = "webhooks.unsubscribe", scope = ApiKeyScope.WEBHOOKS_SUBSCRIBE,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = PUBLIC_API)
    public void unsubscribe(CapabilityCaller caller, UUID subscriptionId) {
        subscriptions.unsubscribe(caller, subscriptionId);
    }
}
