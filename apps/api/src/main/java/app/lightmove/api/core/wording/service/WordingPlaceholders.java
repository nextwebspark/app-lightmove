package app.lightmove.api.core.wording.service;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The {@code {name}} placeholders of a text: what code fills for each reader. */
public final class WordingPlaceholders {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z][A-Za-z0-9]*)}");

    private WordingPlaceholders() {
    }

    public static Set<String> of(String text) {
        Set<String> names = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    /** A brace that is not part of a placeholder, which no reader should see. */
    public static boolean hasStrayBrace(String text) {
        String withoutPlaceholders = PLACEHOLDER.matcher(text).replaceAll("");
        return withoutPlaceholders.indexOf('{') >= 0 || withoutPlaceholders.indexOf('}') >= 0;
    }

    /** A placeholder with no value is left as written, so a missing value shows rather than vanishing. */
    public static String fill(String text, Map<String, String> values) {
        return PLACEHOLDER.matcher(text).replaceAll(match -> {
            String value = values.get(match.group(1));
            return Matcher.quoteReplacement(value != null ? value : match.group());
        });
    }
}
