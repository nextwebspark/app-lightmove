package app.lightmove.api.candidate.model;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A privacy email's words as held, the firm's or Uncava's (#1477), read once and filled for each recipient. */
public record PrivacyEmailWords(String subject, String body, boolean custom) {

    /** Any {@code {{…}}}, so a misspelt name is refused at save rather than sent as braces. */
    public static final Pattern VARIABLE = Pattern.compile("\\{\\{\\s*([^{}]*?)\\s*}}");

    public FilledPrivacyEmail filledWith(Map<String, String> values) {
        return new FilledPrivacyEmail(fill(subject, values), fill(body, values), custom);
    }

    static String fill(String text, Map<String, String> values) {
        Matcher matcher = VARIABLE.matcher(text);
        StringBuilder filled = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(filled, Matcher.quoteReplacement(values.getOrDefault(matcher.group(1), "")));
        }
        return matcher.appendTail(filled).toString();
    }
}
