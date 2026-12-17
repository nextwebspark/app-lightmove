package app.lightmove.api.publicapi.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.apikey.PublicReader;
import app.lightmove.api.publicapi.dto.PublicEvent;
import app.lightmove.api.publicapi.dto.PublicEvents;
import app.lightmove.api.webhook.constant.WebhookEventType;
import app.lightmove.api.webhook.model.IntegrationEventQuery;
import app.lightmove.api.webhook.service.IntegrationEventReach;
import app.lightmove.api.webhook.service.IntegrationEvents;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * The event feed a polling integration reads: the log's envelopes, narrowed to the types the key's scopes read and,
 * for a person, to the positions they work. A position the reader cannot work answers no events, never a refusal.
 */
@Service
@RequiredArgsConstructor
public class PublicEventService {

    public static final int DEFAULT_LIMIT = 25;
    public static final int MAX_LIMIT = 100;

    private final IntegrationEvents events;
    private final IntegrationEventReach reach;
    private final ObjectMapper json;

    @Transactional(readOnly = true)
    public PublicEvents list(PublicReader reader, @Nullable List<String> typeValues, @Nullable UUID positionId,
                             @Nullable Instant since, @Nullable String order, @Nullable Integer limit) {
        Set<String> types = typesReadBy(reader, typeValues);
        boolean oldestFirst = oldestFirst(order);
        int pageSize = pageSize(limit);
        Collection<UUID> positions = positionsHeardBy(reader, positionId);
        List<PublicEvent> found = events.find(new IntegrationEventQuery(reader.workspaceId(), types, positions, since,
                        oldestFirst, pageSize)).stream()
                .map(payload -> json.readValue(payload, PublicEvent.class))
                .toList();
        return new PublicEvents(found);
    }

    /** The types asked, every one of whose scope the key holds; with none asked, every type it may read. */
    private static Set<String> typesReadBy(PublicReader reader, @Nullable List<String> typeValues) {
        if (typeValues == null || typeValues.stream().allMatch(String::isBlank)) {
            return Arrays.stream(WebhookEventType.values())
                    .filter(type -> reader.scopes().contains(type.readScope()))
                    .map(WebhookEventType::value)
                    .collect(Collectors.toSet());
        }
        Set<String> types = new LinkedHashSet<>();
        for (String value : typeValues) {
            if (value.isBlank()) {
                continue;
            }
            WebhookEventType type = WebhookEventType.ofValue(value.strip()).orElseThrow(() ->
                    ApiException.withField(ErrorCode.VALIDATION_FAILED, "types", "Not an event type"));
            if (!reader.scopes().contains(type.readScope())) {
                throw ApiException.withProperty(ErrorCode.API_KEY_SCOPE_MISSING, "requiredScope",
                        type.readScope().value());
            }
            types.add(type.value());
        }
        return types;
    }

    private static boolean oldestFirst(@Nullable String order) {
        if (order == null || order.equals("newest")) {
            return false;
        }
        if (order.equals("oldest")) {
            return true;
        }
        throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "order", "Must be newest or oldest");
    }

    private static int pageSize(@Nullable Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "limit", "Must be between 1 and 100");
        }
        return limit;
    }

    /** Null for every position: a workspace key acting as itself, asking about none in particular. */
    private @Nullable Collection<UUID> positionsHeardBy(PublicReader reader, @Nullable UUID positionId) {
        if (reader.userId() == null) {
            return positionId == null ? null : Set.of(positionId);
        }
        Collection<UUID> asked = positionId == null ? events.positionsOf(reader.workspaceId()) : Set.of(positionId);
        return reach.positionsHeardBy(reader.userId(), reader.workspaceId(), asked);
    }
}
