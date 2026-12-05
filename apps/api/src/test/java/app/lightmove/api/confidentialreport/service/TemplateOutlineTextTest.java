package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.docx.model.OutlineParagraph;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What the model is shown of a template: its layout and words, never a contact an earlier report left in it. */
class TemplateOutlineTextTest {

    @Test
    void contactsAreTakenOutAndLongProseIsCut() {
        String outline = TemplateOutlineText.of(List.of(
                new OutlineParagraph("d.p1", "Contact: jane.doe@example.com, +44 7700 900123", null, false, false,
                        false, null, 0),
                new OutlineParagraph("d.p2", "x".repeat(TemplateOutlineText.LONGEST_PARAGRAPH + 50), null, false,
                        false, false, null, 0)), List.of());

        assertThat(outline).contains("d.p1").contains("Contact:").doesNotContain("jane.doe@example.com")
                .doesNotContain("7700 900123");
        assertThat(outline.lines().filter(line -> line.startsWith("d.p2")).findFirst().orElseThrow().length())
                .isLessThan(TemplateOutlineText.LONGEST_PARAGRAPH + 20);
    }
}
