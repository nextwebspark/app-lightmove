package app.lightmove.api.core.wording.model;

/** A text in another language, and {@code from}: the start of the SHA-256 of the English it was translated from. */
public record WordingTranslation(String text, String from) {

    public static final int FROM_LENGTH = 12;

    public boolean translates(WordingEntry entry) {
        return entry.shippedSha256().startsWith(from);
    }
}
