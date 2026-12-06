package app.lightmove.api.core.email.service;

import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.email.render.EmailNote;
import app.lightmove.api.core.email.render.EmailParagraph;
import app.lightmove.api.core.email.render.EmailPhrase;
import app.lightmove.api.core.wording.service.WordingPlaceholders;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of a system email as they serve now: a published edit from Platform → Wording, else what shipped. A
 * value still reaches the sentence only as an {@link EmailPhrase}, so an edit can move it but never unescape it.
 */
public interface EmailWords {

    /** The text with its {@code {placeholders}} unfilled. */
    String template(EmailWording wording);

    /** The shipped words, for a test that builds an email without the platform's release. */
    static EmailWords shipped() {
        return EmailWording::shippedText;
    }

    /** A subject or a heading: plain text, which the renderer escapes where it must. */
    default String text(EmailWording wording, Map<String, String> values) {
        return WordingPlaceholders.fill(template(wording), values);
    }

    default String text(EmailWording wording) {
        return template(wording);
    }

    default EmailParagraph paragraph(EmailWording wording, Map<String, EmailPhrase> values) {
        EmailSentence sentence = EmailSentence.of(template(wording), values);
        return new EmailParagraph(sentence.format(), sentence.phrases());
    }

    default EmailParagraph paragraph(EmailWording wording) {
        return paragraph(wording, Map.of());
    }

    default EmailNote note(EmailWording wording, Map<String, EmailPhrase> values) {
        EmailSentence sentence = EmailSentence.of(template(wording), values);
        return new EmailNote(sentence.format(), sentence.phrases());
    }

    default EmailNote note(EmailWording wording) {
        return note(wording, Map.of());
    }

    /** A worded sentence as the renderer takes it: {@code %s} per phrase in order, a literal percent sign doubled. */
    record EmailSentence(String format, List<EmailPhrase> phrases) {

        private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z][A-Za-z0-9]*)}");

        static EmailSentence of(String text, Map<String, EmailPhrase> values) {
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
}
