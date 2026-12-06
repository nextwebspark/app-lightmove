package app.lightmove.api.core.email.model;

import app.lightmove.api.core.email.render.EmailPhrase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A worded sentence as the renderer takes it: {@code %s} per phrase in order, a literal percent sign doubled. */
public record EmailSentence(String format, List<EmailPhrase> phrases) {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z][A-Za-z0-9]*)}");

    public static EmailSentence of(String text, Map<String, EmailPhrase> values) {
        StringBuilder format = new StringBuilder();
        List<EmailPhrase> phrases = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        int from = 0;
        while (matcher.find()) {
            format.append(text, from, matcher.start()).append('\0');
            EmailPhrase phrase = values.get(matcher.group(1));
            // A placeholder with no value is left as written, as WordingPlaceholders.fill leaves it.
            phrases.add(phrase != null ? phrase : EmailPhrase.plain(matcher.group()));
            from = matcher.end();
        }
        format.append(text.substring(from));
        return new EmailSentence(format.toString().replace("%", "%%").replace("\0", "%s"), phrases);
    }
}
