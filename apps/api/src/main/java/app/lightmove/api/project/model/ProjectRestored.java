package app.lightmove.api.project.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** A position came back from the archive. Published inside the restoring transaction. */
@NamedInterface(name = "api", propagate = false)
public record ProjectRestored(UUID workspaceId, UUID projectId, UUID actorUserId) {}
