package app.lightmove.api.core.migration.model;

import app.lightmove.api.core.migration.constant.SourceSystem;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One record a migration writes: where it came from, and when the source says it happened. A null time writes it as
 * of now. Never in the future: a row dated ahead of now would sort above everything written since.
 */
public record ImportedWrite(SourceSystem source, @Nullable Instant occurredAt) {

    public ImportedWrite {
        Objects.requireNonNull(source, "source");
        if (occurredAt != null && occurredAt.isAfter(Instant.now())) {
            throw new IllegalArgumentException("An imported write cannot be dated in the future");
        }
    }

    public static ImportedWrite asOfNow(SourceSystem source) {
        return new ImportedWrite(source, null);
    }
}
