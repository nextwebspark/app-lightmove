package app.lightmove.api.project.model;

import java.util.UUID;

/** A position came back from the archive. Published inside the restoring transaction. */
public record ProjectRestored(UUID workspaceId, UUID projectId, UUID actorUserId) {}
