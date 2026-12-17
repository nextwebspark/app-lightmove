package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(name = "Event", description = "Something that happened on a position: the same envelope a webhook delivery "
        + "of it carries, naming records by id and statuses by key")
public record PublicEvent(
        @Schema(description = "The event's id, the webhook-id of every delivery of it: dedupe on it") UUID id,
        @Schema(description = "What happened", example = "candidate.status_changed") String type,
        @Schema(description = "When it happened") Instant occurredAt,
        @Schema(description = "The workspace it happened in") UUID workspaceId,
        @Schema(description = "Who made the change") PublicEventActor actor,
        @Schema(description = "The event's own fields, by type; every type names its positionId", example = """
                {"positionId":"3f6c…","candidateId":"9a41…","personId":"c2d0…","fromStatus":"identified",\
                "toStatus":"contacted","toStatusLabel":"Contacted","outOfProcess":false}""")
        Map<String, Object> data
) {}
