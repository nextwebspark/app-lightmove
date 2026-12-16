package app.lightmove.api.core.wording.model;

/** A published edit of one text, and the hash of the shipped text it was written against. */
public record WordingOverride(String text, String shippedSha256) {
}
