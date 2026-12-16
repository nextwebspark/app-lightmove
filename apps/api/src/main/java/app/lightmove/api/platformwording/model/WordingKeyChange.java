package app.lightmove.api.platformwording.model;

import java.time.Instant;

/** One release's change of one text, with who published it. */
public record WordingKeyChange(
        int version,
        String from,
        String to,
        String note,
        String publishedBy,
        Instant publishedAt
) {
}
