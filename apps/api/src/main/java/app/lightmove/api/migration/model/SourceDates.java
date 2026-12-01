package app.lightmove.api.migration.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** When the source system says a record was created and last changed; either may be unknown. */
public record SourceDates(@Nullable Instant createdAt, @Nullable Instant updatedAt) {

    public static final SourceDates UNKNOWN = new SourceDates(null, null);
}
