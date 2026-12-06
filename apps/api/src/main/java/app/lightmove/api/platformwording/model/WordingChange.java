package app.lightmove.api.platformwording.model;

/** One text a release changed: what served before it and what serves in it. */
public record WordingChange(String key, String from, String to) {
}
