package app.lightmove.api.webhook.model;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Which of a workspace's logged events to answer: of these types, about these positions (every position when null),
 * at or after {@code since}, newest or oldest first, at most {@code limit}.
 */
public record IntegrationEventQuery(
        UUID workspaceId,
        Set<String> types,
        @Nullable Collection<UUID> positionIds,
        @Nullable Instant since,
        boolean oldestFirst,
        int limit
) {

    public IntegrationEventQuery {
        types = Set.copyOf(types);
    }
}
