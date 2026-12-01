package app.lightmove.api.project.model;

import java.util.UUID;

/** A position was opened: published inside the creating transaction. */
public record ProjectCreated(UUID workspaceId, UUID projectId, String positionTitle, UUID createdBy) {}
