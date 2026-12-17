package app.lightmove.api.webhook.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An API key's own webhook subscription, as its key reads it back: never its secret. */
public record WebhookSubscription(
        UUID id,
        String url,
        List<String> events,
        @Nullable UUID positionId,
        String status,
        Instant createdAt
) {

    public static WebhookSubscription of(WebhookEndpoint endpoint) {
        return new WebhookSubscription(endpoint.getId(), endpoint.getUrl(), endpoint.getEvents(),
                endpoint.getPositionId(), endpoint.getStatus(), endpoint.getCreatedAt());
    }
}
