package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "WebhookSubscriptions", description = "The calling key's own subscriptions, oldest first")
public record PublicWebhookSubscriptions(
        @Schema(description = "The subscriptions") List<PublicWebhookSubscription> subscriptions) {}
