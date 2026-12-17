package app.lightmove.api.publicapi.dto;

import app.lightmove.api.webhook.model.WebhookSubscription;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(name = "WebhookSubscription", description = "An address this key registered for events, without its secret")
public record PublicWebhookSubscription(
        @Schema(description = "The subscription's id") UUID id,
        @Schema(description = "Where events are sent") String url,
        @Schema(description = "The event types sent") List<String> events,
        @Schema(description = "The one position whose events are sent; null for every position the key hears",
                nullable = true) UUID positionId,
        @Schema(description = "ACTIVE, or DISABLED after 20 failed deliveries in a row", example = "ACTIVE")
        String status,
        @Schema(description = "When it was made") Instant createdAt
) {

    public static PublicWebhookSubscription of(WebhookSubscription subscription) {
        return new PublicWebhookSubscription(subscription.id(), subscription.url(), subscription.events(),
                subscription.positionId(), subscription.status(), subscription.createdAt());
    }
}
