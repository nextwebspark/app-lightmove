package app.lightmove.api.migration.dto;

import java.util.UUID;

/** A workspace the New migration dialog offers as the firm. */
public record MigrationFirmResponse(UUID id, String name, String slug) {
}
