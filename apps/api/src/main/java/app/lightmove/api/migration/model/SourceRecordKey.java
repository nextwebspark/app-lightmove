package app.lightmove.api.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import java.util.Objects;

/** A record's identity in the system it came from: the system, its entity in the bundle, and its id there. */
public record SourceRecordKey(SourceSystem system, String entity, String id) {

    public static final int MAX_ENTITY = 32;
    public static final int MAX_ID = 200;

    public SourceRecordKey {
        Objects.requireNonNull(system, "system");
        if (entity == null || entity.isBlank() || entity.length() > MAX_ENTITY) {
            throw new IllegalArgumentException("A source entity is 1 to " + MAX_ENTITY + " characters");
        }
        if (id == null || id.isBlank() || id.length() > MAX_ID) {
            throw new IllegalArgumentException("A source id is 1 to " + MAX_ID + " characters");
        }
    }
}
