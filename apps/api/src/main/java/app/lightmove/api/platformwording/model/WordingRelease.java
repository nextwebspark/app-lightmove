package app.lightmove.api.platformwording.model;

import app.lightmove.api.core.wording.model.WordingOverride;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** A published wording release. {@code publishedBy} is a name, null for the shipped release or an erased account. */
public record WordingRelease(
        int version,
        Map<String, WordingOverride> overrides,
        List<WordingChange> changes,
        String note,
        String publishedBy,
        Instant publishedAt
) {
}
