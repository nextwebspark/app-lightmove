package app.lightmove.api.migration.dto;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One source value of the Map step and its answer. {@code label} is the status, user or tag name or the field's key;
 * {@code email} is a source user's, read from the export to match and never kept; {@code samples} are a field's, an
 * address or a phone shortened. {@code left} is a row the dry run waits on.
 */
public record MappingRowResponse(
        String sourceKey,
        String label,
        long count,
        long secondCount,
        @Nullable String email,
        List<String> samples,
        @Nullable String target,
        @Nullable String targetDetail,
        boolean matchedByEmail,
        boolean left,
        @Nullable String decidedByName,
        @Nullable Instant decidedAt
) {
}
