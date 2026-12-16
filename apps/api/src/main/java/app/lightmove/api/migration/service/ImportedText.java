package app.lightmove.api.migration.service;

import app.lightmove.api.common.constant.NoteFormat;
import app.lightmove.api.migration.constant.SourceTextFormat;
import app.lightmove.api.migration.model.ConvertedText;
import org.springframework.stereotype.Component;

/**
 * A source system's note or message body in a form Uncava stores (F6): HTML becomes Markdown, RTF becomes plain text,
 * and anything longer than the field holds is cut at a paragraph and marked, its whole text kept by the loader as an
 * attached original.
 */
@Component
public class ImportedText {

    public static final String OVERFLOW_NOTICE = "\n\n(continued in the attached original document)";

    public ConvertedText convert(String body, SourceTextFormat format, int maxLength) {
        if (maxLength <= OVERFLOW_NOTICE.length()) {
            throw new IllegalArgumentException("A field of " + maxLength + " characters holds no overflow notice");
        }
        String source = body == null ? "" : body;
        String text = switch (format) {
            case PLAIN -> source.strip();
            case HTML -> HtmlMarkdown.convert(source);
            case RTF -> RtfText.convert(source);
        };
        NoteFormat stored = format == SourceTextFormat.HTML ? NoteFormat.MARKDOWN : NoteFormat.PLAIN;
        if (text.codePointCount(0, text.length()) <= maxLength) {
            return new ConvertedText(text, stored, false);
        }
        return new ConvertedText(cut(text, maxLength - OVERFLOW_NOTICE.length(), stored) + OVERFLOW_NOTICE, stored,
                true);
    }

    /** At the last paragraph, else line, else space that fits; never inside a character or a Markdown escape. */
    private static String cut(String text, int room, NoteFormat format) {
        String head = text.substring(0, text.offsetByCodePoints(0, room));
        int at = head.lastIndexOf("\n\n");
        if (at < room / 2) {
            at = head.lastIndexOf('\n');
        }
        if (at < room / 2) {
            at = head.lastIndexOf(' ');
        }
        String kept = (at >= room / 2 ? head.substring(0, at) : head).stripTrailing();
        if (format == NoteFormat.MARKDOWN) {
            int trailingEscapes = 0;
            for (int i = kept.length() - 1; i >= 0 && kept.charAt(i) == '\\'; i--) {
                trailingEscapes++;
            }
            if (trailingEscapes % 2 == 1) {
                kept = kept.substring(0, kept.length() - 1);
            }
        }
        return kept;
    }
}
