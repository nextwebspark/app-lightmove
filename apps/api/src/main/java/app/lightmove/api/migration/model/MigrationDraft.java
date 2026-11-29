package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import java.util.UUID;

/** A migration about to be written: the firm, where its data comes from, and who asked for it. */
public record MigrationDraft(UUID firmWorkspaceId, SourceSystem source, String label, UUID createdBy) {
}
