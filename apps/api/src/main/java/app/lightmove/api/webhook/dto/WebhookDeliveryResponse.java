package app.lightmove.api.webhook.dto;

import app.lightmove.api.webhook.model.WebhookDeliveryRow;
import java.time.Instant;
import java.util.UUID;

/** One delivery in an endpoint's log: what was sent and what became of it, never its payload. */
public record WebhookDeliveryResponse(UUID id, UUID eventId, String eventType, String status, int attempts,
                                      Integer lastStatusCode, String lastError, Instant createdAt,
                                      Instant deliveredAt) {

    public static WebhookDeliveryResponse of(WebhookDeliveryRow row) {
        return new WebhookDeliveryResponse(row.id(), row.eventId(), row.eventType(), row.status(), row.attempts(),
                row.lastStatusCode(), row.lastError(), row.createdAt(), row.deliveredAt());
    }
}
