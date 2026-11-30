package app.lightmove.api.migration.model;

import org.jspecify.annotations.Nullable;

/** A source user as staged: its id, name and the address read to match it, which nothing writes anywhere. */
public record StagedUser(String sourceId, String name, @Nullable String email) {
}
