package app.lightmove.api.core.docx.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** A part nested deeper than any walk of it can follow is refused as it is read, never by a stack overflow later. */
class DocxXmlTest {

    @Test
    void aPartNestedPastTheLimitIsRefusedAsUnreadable() {
        assertThat(DocxXml.parse(nested(DocxXml.MAX_ELEMENT_DEPTH)).getDocumentElement().getLocalName())
                .isEqualTo("sdt");
        assertThatThrownBy(() -> DocxXml.parse(nested(DocxXml.MAX_ELEMENT_DEPTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DocxXml.parse(nested(100_000))).isInstanceOf(IllegalArgumentException.class);
    }

    private static byte[] nested(int depth) {
        String open = "<w:sdt xmlns:w=\"" + DocxXml.W + "\">";
        return (open + "<w:sdt>".repeat(depth - 1) + "</w:sdt>".repeat(depth)).getBytes(StandardCharsets.UTF_8);
    }
}
