package app.lightmove.api.confidentialreport.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Whether a passage the model gave is in the text it was given, word for word: case, whitespace runs, curly quotes and
 * long dashes are folded, so a faithful copy that wrapped across lines counts and anything reworded does not.
 */
final class VerbatimText {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final String haystack;

    VerbatimText(String source) {
        this.haystack = normalised(source);
    }

    boolean contains(String passage) {
        if (passage == null || passage.isBlank()) {
            return false;
        }
        String needle = normalised(passage);
        return !needle.isEmpty() && haystack.contains(needle);
    }

    /** The text as compared: blank for none. */
    static String normalised(String text) {
        if (text == null) {
            return "";
        }
        String folded = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replace('‘', '\'').replace('’', '\'')
                .replace('“', '"').replace('”', '"')
                .replace('–', '-').replace('—', '-').replace('‒', '-')
                .replace(' ', ' ')
                .toLowerCase(Locale.ROOT);
        return WHITESPACE.matcher(folded).replaceAll(" ").strip();
    }
}
