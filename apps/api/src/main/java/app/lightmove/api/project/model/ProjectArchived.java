package app.lightmove.api.project.model;

import java.time.Instant;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * A position was archived, published in the transaction that archives it; listeners stop its work in that one.
 * {@code archivedAt} is the moment recorded on the position, which a consent for it counts from (#1475).
 */
@NamedInterface(name = "api", propagate = false)
public record ProjectArchived(UUID workspaceId, UUID projectId, UUID actorUserId, Instant archivedAt) {}
