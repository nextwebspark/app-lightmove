package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import java.util.UUID;

/** A migration about to be written. */
public record MigrationDraft(UUID firmWorkspaceId, SourceSystem source, String label, UUID createdBy) {
}
