package app.lightmove.api.webhook.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** A new endpoint: its HTTPS address and the events it hears about. */
public record WebhookEndpointRequest(
        @NotBlank(message = "Enter the endpoint's address") @Size(max = 2000, message = "An address is at most 2,000 characters")
        String url,
        @NotEmpty(message = "Choose at least one event")
        @Size(max = 10, message = "Choose at most 10 events") List<String> events
) {}
