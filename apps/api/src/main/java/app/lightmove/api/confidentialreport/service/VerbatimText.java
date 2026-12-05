package app.lightmove.api.confidentialreport.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Whether what the model gave is in the text it was given, word for word: case, whitespace runs, curly quotes, dashes
 * and invisible formatting characters are folded, so a faithful copy that wrapped across lines counts and anything
 * reworded does not.
 */
final class VerbatimText {

    /** A passage shorter than this, once folded, is found in almost any material, so it grounds nothing. */
    static final int SHORTEST_PASSAGE = 12;

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern FORMATTING = Pattern.compile("\\p{Cf}");
    private static final Pattern DASH = Pattern.compile("[\\p{Pd}\\u2212]");

    private final String haystack;

    VerbatimText(String source) {
        this.haystack = normalised(source);
    }

    /** A value copied from the text: a name, a title, a date, however short. */
    boolean contains(String value) {
        String needle = normalised(value);
        return !needle.isEmpty() && haystack.contains(needle);
    }

    /** A passage cited as what something rests on: long enough to mean something, and in the text. */
    boolean grounds(String passage) {
        String needle = normalised(passage);
        return needle.length() >= SHORTEST_PASSAGE && haystack.contains(needle);
    }

    /** The text as compared: blank for none. */
    static String normalised(String text) {
        if (text == null) {
            return "";
        }
        String unformatted = FORMATTING.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).replaceAll("");
        String folded = DASH.matcher(unformatted).replaceAll("-")
                .replace('‘', '\'').replace('’', '\'')
                .replace('“', '"').replace('”', '"')
                .toLowerCase(Locale.ROOT);
        return WHITESPACE.matcher(folded).replaceAll(" ").strip();
    }
}
