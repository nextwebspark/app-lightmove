package app.lightmove.api.migration.service;

import java.io.IOException;
import java.io.StringReader;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.rtf.RTFEditorKit;

/** An RTF body's words, as plain text: the JDK's reader keeps the text and drops the formatting. */
final class RtfText {

    private RtfText() {
    }

    static String convert(String rtf) {
        if (!rtf.stripLeading().startsWith("{\\rtf")) {
            return rtf.strip();
        }
        DefaultStyledDocument document = new DefaultStyledDocument();
        try {
            new RTFEditorKit().read(new StringReader(rtf), document, 0);
            return document.getText(0, document.getLength()).replaceAll("[ \\t]+\\n", "\n")
                    .replaceAll("\\n{3,}", "\n\n").strip();
        } catch (IOException | BadLocationException unreadable) {
            throw new IllegalArgumentException("The RTF body could not be read", unreadable);
        }
    }
}
