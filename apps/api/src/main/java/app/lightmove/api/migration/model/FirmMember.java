package app.lightmove.api.migration.model;

import java.util.UUID;

/** One of the firm's active staff. The address is read to match a source user, and is never sent to the console. */
public record FirmMember(UUID userId, String name, String email) {
}
