package app.lightmove.api.platformwording.dto;

import app.lightmove.api.platformwording.model.WordingReleaseLine;
import java.time.Instant;

/** A release as the Releases tab lists it. {@code publishedBy} is null for the shipped release. */
public record WordingReleaseSummary(
        int version,
        String note,
        int changeCount,
        String publishedBy,
        Instant publishedAt,
        boolean live
) {

    public static WordingReleaseSummary of(WordingReleaseLine line, int liveVersion) {
        return new WordingReleaseSummary(line.version(), line.note(), line.changeCount(), line.publishedBy(),
                line.publishedAt(), line.version() == liveVersion);
    }
}
