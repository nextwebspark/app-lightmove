package app.lightmove.api.migration.dto;

import java.util.UUID;

/** One of the firm's active staff a source user can be written as. */
public record MappingMemberOption(UUID userId, String name) {
}
