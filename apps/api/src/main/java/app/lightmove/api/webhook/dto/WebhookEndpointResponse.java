package app.lightmove.api.webhook.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An endpoint as Settings → Webhooks lists it; its secret is never among its fields. */
public record WebhookEndpointResponse(UUID id, String url, List<String> events, String status,
                                      int consecutiveFailures, UUID createdBy, String createdByName,
                                      Instant createdAt, String lastDeliveryStatus, Integer lastStatusCode,
                                      String lastError, Instant lastDeliveryAt) {}
