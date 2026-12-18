package app.lightmove.api.core.wording.service;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.core.wording.model.WordingEntry;
import app.lightmove.api.core.wording.model.WordingOverride;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The {@code {name}} placeholders of a text: what code fills for each reader. A plain text is filled as it always was;
 * only a text using a plural or a select reads as an ICU message ({@link WordingMessages}).
 */
public final class WordingPlaceholders {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z][A-Za-z0-9]*)}");

    private WordingPlaceholders() {
    }

    public static Set<String> of(String text) {
        if (WordingMessages.choosesWords(text)) {
            return WordingMessages.argumentsOf(text);
        }
        Set<String> names = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    /** An edit's text when it can serve: none when its placeholders no longer match the shipped text's. */
    public static Optional<String> servingEdit(WordingEntry entry, WordingOverride override) {
        if (override == null || !of(override.text()).equals(entry.placeholders())) {
            return Optional.empty();
        }
        return Optional.of(override.text());
    }

    /** A brace that is not part of a placeholder, which no reader should see: a plural or a select counts as one. */
    public static boolean hasStrayBrace(String text) {
        return !isPlain(text);
    }

    /** A placeholder with no value is left as written, so a missing value shows rather than vanishing. */
    public static String fill(String text, Map<String, String> values) {
        return fill(text, Language.EN, values);
    }

    /** As {@link #fill(String, Map)}; a plural given a value that is no number throws, for the caller to fall back. */
    public static String fill(String text, Language language, Map<String, ?> values) {
        if (WordingMessages.choosesWords(text)) {
            return WordingMessages.format(text, language, values);
        }
        return PLACEHOLDER.matcher(text).replaceAll(match -> {
            Object value = values.get(match.group(1));
            return Matcher.quoteReplacement(value != null ? value.toString() : match.group());
        });
    }

    private static boolean isPlain(String text) {
        String withoutPlaceholders = PLACEHOLDER.matcher(text).replaceAll("");
        return withoutPlaceholders.indexOf('{') < 0 && withoutPlaceholders.indexOf('}') < 0;
    }
}
