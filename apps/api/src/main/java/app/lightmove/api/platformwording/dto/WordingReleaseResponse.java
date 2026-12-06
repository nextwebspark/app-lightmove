package app.lightmove.api.platformwording.dto;

import app.lightmove.api.platformwording.model.WordingRelease;
import java.time.Instant;
import java.util.List;

/** One release with the texts it changed. */
public record WordingReleaseResponse(
        int version,
        String note,
        String publishedBy,
        Instant publishedAt,
        boolean live,
        List<WordingChangeResponse> changes
) {

    public static WordingReleaseResponse of(WordingRelease release, int liveVersion) {
        return new WordingReleaseResponse(release.version(), release.note(), release.publishedBy(),
                release.publishedAt(), release.version() == liveVersion,
                release.changes().stream().map(WordingChangeResponse::of).toList());
    }
}
