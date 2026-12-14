package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Events", description = "Events of the last 30 days, in the order asked")
public record PublicEvents(@Schema(description = "The events") List<PublicEvent> events) {}
