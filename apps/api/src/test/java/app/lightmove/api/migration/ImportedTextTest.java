package app.lightmove.api.migration;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.common.constant.NoteFormat;
import app.lightmove.api.migration.constant.SourceTextFormat;
import app.lightmove.api.migration.model.ConvertedText;
import app.lightmove.api.migration.service.ImportedText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImportedTextTest {

    private final ImportedText converter = new ImportedText();

    private String html(String body) {
        ConvertedText converted = converter.convert(body, SourceTextFormat.HTML, 10_000);
        assertThat(converted.format()).isEqualTo(NoteFormat.MARKDOWN);
        return converted.text();
    }

    @Test
    @DisplayName("paragraphs, emphasis and line breaks become Markdown")
    void paragraphsAndEmphasis() {
        assertThat(html("<p>Met <b>Layla</b> at <i>Gulf Air</i>.</p><p>Second<br>line</p>"))
                .isEqualTo("Met **Layla** at *Gulf Air*.\n\nSecond\\\nline");
    }

    @Test
    @DisplayName("lists keep their items, nested ones indented")
    void lists() {
        assertThat(html("<ul><li>One</li><li>Two<ol><li>Inner</li></ol></li></ul>"))
                .isEqualTo("- One\n- Two\n\n    1. Inner");
    }

    @Test
    @DisplayName("a web link is kept; a script link keeps only its words")
    void links() {
        assertThat(html("<a href=\"https://example.com/a(b)\">profile</a> and <a href=\"javascript:alert(1)\">x</a>"))
                .isEqualTo("[profile](<https://example.com/a(b)>) and x");
    }

    @Test
    @DisplayName("what the source typed is never read as formatting it never had")
    void sourceCharactersAreEscaped() {
        assertThat(html("<p>- not a list</p><p>1. nor this</p><p>*stars* and #hash and [link](x)</p>"))
                .isEqualTo("\\- not a list\n\n1\\. nor this\n\n\\*stars\\* and \\#hash and \\[link\\](x)");
    }

    @Test
    @DisplayName("a line of dashes or equals signs stays text, never a rule or a heading")
    void rulesAndUnderlinesAreEscaped() {
        assertThat(html("<p>Name<br>===</p><p>---</p><p>--</p>")).isEqualTo("Name\\\n\\===\n\n\\---\n\n\\--");
    }

    @Test
    @DisplayName("a line break that ends a block leaves no backslash behind")
    void aTrailingBreakInABlockIsDropped() {
        assertThat(html("<div>Thanks<br></div><div>Omar<br></div>")).isEqualTo("Thanks\n\nOmar");
    }

    @Test
    @DisplayName("scripts and styles vanish; headings and quotes stay")
    void dropsAndBlocks() {
        assertThat(html("<style>p{}</style><script>x()</script><h2>Call</h2><blockquote>Said yes</blockquote>"))
                .isEqualTo("## Call\n\n> Said yes");
    }

    @Test
    @DisplayName("plain text stays plain, and RTF loses its formatting but keeps its words")
    void plainAndRtf() {
        assertThat(converter.convert("  as typed *here*  ", SourceTextFormat.PLAIN, 100))
                .isEqualTo(new ConvertedText("as typed *here*", NoteFormat.PLAIN, false));
        ConvertedText rtf = converter.convert("{\\rtf1\\ansi{\\fonttbl\\f0\\fswiss Helvetica;}\\f0\\pard "
                + "Spoke to {\\b Omar} today.\\par}", SourceTextFormat.RTF, 100);
        assertThat(rtf.format()).isEqualTo(NoteFormat.PLAIN);
        assertThat(rtf.text()).isEqualTo("Spoke to Omar today.");
    }

    @Test
    @DisplayName("a body longer than the field is cut at a paragraph and says the rest is attached")
    void overflowIsCutAndMarked() {
        String body = "The first paragraph of this note.\n\n" + "word ".repeat(40);
        ConvertedText cut = converter.convert(body, SourceTextFormat.PLAIN, 100);

        assertThat(cut.overflowed()).isTrue();
        assertThat(cut.text()).isEqualTo("The first paragraph of this note." + ImportedText.OVERFLOW_NOTICE);
        assertThat(cut.text().length()).isLessThanOrEqualTo(100);
    }

    @Test
    @DisplayName("a cut never leaves a dangling escape")
    void overflowNeverSplitsAnEscape() {
        String body = "<p>" + "a".repeat(51) + "*" + "b".repeat(100) + "</p>";
        ConvertedText cut = converter.convert(body, SourceTextFormat.HTML, 100);

        assertThat(cut.overflowed()).isTrue();
        assertThat(cut.text()).doesNotContain("\\" + ImportedText.OVERFLOW_NOTICE);
    }
}
