package app.lightmove.api.migration.model;

import app.lightmove.api.migration.constant.MigratedEntity;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The Uncava row a migrated record became, and the person it belongs to when it is one of theirs. A person is their own:
 * the retention guards find a migrated person through {@code personId} (V262's check holds it to {@code id}).
 */
public record MigratedTarget(MigratedEntity entity, UUID id, @Nullable UUID personId) {

    public MigratedTarget {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(id, "id");
        if (entity == MigratedEntity.PERSON) {
            if (personId != null && !personId.equals(id)) {
                throw new IllegalArgumentException("A migrated person belongs to no one but themselves");
            }
            personId = id;
        }
    }

    public static MigratedTarget person(UUID personId) {
        return new MigratedTarget(MigratedEntity.PERSON, personId, personId);
    }
}
