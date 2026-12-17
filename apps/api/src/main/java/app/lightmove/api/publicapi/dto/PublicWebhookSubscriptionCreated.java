package app.lightmove.api.publicapi.dto;

import app.lightmove.api.webhook.model.IssuedWebhookSubscription;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(name = "WebhookSubscriptionCreated", description = "A new subscription, with the secret its messages are "
        + "signed with: answered here once and never again")
public record PublicWebhookSubscriptionCreated(
        @Schema(description = "The subscription's id") UUID id,
        @Schema(description = "Where events are sent") String url,
        @Schema(description = "The event types sent") List<String> events,
        @Schema(description = "The one position whose events are sent; null for every position the key hears",
                nullable = true) UUID positionId,
        @Schema(description = "The signing secret, whsec_ and base64: verify each message's webhook-signature with it")
        String secret,
        @Schema(description = "When it was made") Instant createdAt
) {

    public static PublicWebhookSubscriptionCreated of(IssuedWebhookSubscription issued) {
        return new PublicWebhookSubscriptionCreated(issued.subscription().id(), issued.subscription().url(),
                issued.subscription().events(), issued.subscription().positionId(), issued.secret(),
                issued.subscription().createdAt());
    }

    @Override
    public String toString() {
        return "PublicWebhookSubscriptionCreated[id=" + id + ", secret=<redacted>]";
    }
}
