package app.lightmove.api.webhook.model;

import java.time.Instant;
import java.util.UUID;

/** One delivery as its endpoint's log lists it, and as the dispatcher claims it. */
public record WebhookDeliveryRow(UUID id, UUID endpointId, UUID eventId, String eventType, String payload,
                                 String status, int attempts, Integer lastStatusCode, String lastError,
                                 Instant createdAt, Instant deliveredAt) {}
