package app.lightmove.api.webhook.dto;

import jakarta.validation.constraints.Size;
import java.util.List;

/** What an endpoint hears about, and whether it is on; a null leaves either as it is. */
public record UpdateWebhookEndpointRequest(@Size(min = 1, max = 10, message = "Choose at least one event")
                                           List<String> events, Boolean enabled) {}
