package app.lightmove.api.core.email.service;

import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.email.model.EmailSentence;
import app.lightmove.api.core.email.render.EmailNote;
import app.lightmove.api.core.email.render.EmailParagraph;
import app.lightmove.api.core.email.render.EmailPhrase;
import app.lightmove.api.core.wording.service.WordingPlaceholders;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The words of a system email as they serve now: a published edit from Platform → Wording, else what shipped. A
 * value still reaches the sentence only as an {@link EmailPhrase}, so an edit can move it but never unescape it.
 */
public interface EmailWords {

    Pattern WHITESPACE_RUN = Pattern.compile("\\s+");

    /** The text with its {@code {placeholders}} unfilled. */
    String template(EmailWording wording);

    /** The shipped words, for a test that builds an email without the platform's release. */
    static EmailWords shipped() {
        return EmailWording::shippedText;
    }

    /**
     * A subject or a heading: plain text, which the renderer escapes where it must, on one line however it was
     * typed, since a line break in a subject is a broken header.
     */
    default String text(EmailWording wording, Map<String, String> values) {
        return WordingPlaceholders.fill(WHITESPACE_RUN.matcher(template(wording)).replaceAll(" ").strip(), values);
    }

    default String text(EmailWording wording) {
        return text(wording, Map.of());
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
}
