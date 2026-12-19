package app.lightmove.api.platformwording.model;

import java.time.Instant;

/** A release as the list shows it, without its texts. */
public record WordingReleaseLine(int version, String note, int changeCount, String publishedBy, Instant publishedAt) {
}
