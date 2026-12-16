package app.lightmove.api.migration.model;

import java.util.UUID;

/** A migration's bundle finished uploading and waits for its check: heard after commit, to wake the worker. */
public record MigrationCheckQueued(UUID migrationId) {
}
