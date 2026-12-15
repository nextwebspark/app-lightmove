package app.lightmove.api.publicapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Where an automation tool wants events sent, and which. */
@Schema(name = "NewWebhookSubscription")
@JsonIgnoreProperties(ignoreUnknown = false)
public record PublicNewWebhookSubscription(
        @Schema(description = "An https:// address on the public internet", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "https://hooks.example.com/uncava")
        @NotBlank(message = "An address is required")
        @Size(max = 2000, message = "An address is at most 2000 characters")
        String url,
        @ArraySchema(arraySchema = @Schema(description = "The event types to send, each read under its own scope",
                requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(example = "candidate.status_changed"))
        @NotEmpty(message = "Name at least one event")
        List<String> events,
        @Schema(description = "Only this position's events; every position the key hears when left out")
        UUID positionId
) {}
