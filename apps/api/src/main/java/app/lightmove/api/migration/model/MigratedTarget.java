package app.lightmove.api.migration.model;

import app.lightmove.api.migration.constant.MigratedEntity;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The Uncava row a migrated record became, and the person it belongs to when it is one of theirs. */
public record MigratedTarget(MigratedEntity entity, UUID id, @Nullable UUID personId) {

    public MigratedTarget {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(id, "id");
    }
}
