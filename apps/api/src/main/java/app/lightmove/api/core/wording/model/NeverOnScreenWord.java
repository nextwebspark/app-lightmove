package app.lightmove.api.core.wording.model;

/** A word no edit may put on screen: a vendor, an internal word, the old product name. */
public record NeverOnScreenWord(String word, boolean caseSensitive) {
}
