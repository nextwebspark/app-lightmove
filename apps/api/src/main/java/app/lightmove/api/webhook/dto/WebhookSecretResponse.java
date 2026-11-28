package app.lightmove.api.webhook.dto;

/** The endpoint with its signing secret: answered once, when the endpoint is made or its secret rotated. */
public record WebhookSecretResponse(WebhookEndpointResponse endpoint, String secret) {}
