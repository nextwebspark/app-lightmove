package app.lightmove.api.core.docx.service;

import static app.lightmove.api.core.docx.service.TestDocx.p;
import static app.lightmove.api.core.docx.service.TestDocx.pictureParagraph;
import static app.lightmove.api.core.docx.service.TestDocx.row;
import static app.lightmove.api.core.docx.service.TestDocx.splitParagraph;
import static app.lightmove.api.core.docx.service.TestDocx.table;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import app.lightmove.api.core.docx.model.OutlineParagraph;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

/** Every paragraph and row named the same on every read, and the edits a tagger makes at those names. */
class DocxOutlineTest {

    private static final String TEXT_BOX = "<w:p><w:r><mc:AlternateContent xmlns:mc=\"" + DocxXml.MC + "\">"
            + "<mc:Choice Requires=\"wps\"><w:drawing><w:txbxContent>" + p("Candidate name") + "</w:txbxContent>"
            + "</w:drawing></mc:Choice><mc:Fallback><w:pict><w:txbxContent>" + p("Candidate name")
            + "</w:txbxContent></w:pict></mc:Fallback></mc:AlternateContent></w:r></w:p>";

    @Test
    void namesTheBodyTablesTextBoxesAndHeaderInOrder() {
        DocxOutline outline = outlineOf(p("Confidential report") + table(row(p("Name:"), p("xxx")),
                row(p("Location:"), splitParagraph("Dub", "ai"))) + TEXT_BOX + pictureParagraph(""), p("Firm"));

        assertThat(outline.paragraphs()).extracting(OutlineParagraph::id, OutlineParagraph::text)
                .containsExactly(
                        tuple("d.p1", "Confidential report"),
                        tuple("d.p2", "Name:"),
                        tuple("d.p3", "xxx"),
                        tuple("d.p4", "Location:"),
                        tuple("d.p5", "Dubai"),
                        tuple("d.p6", ""),
                        tuple("d.p7", "Candidate name"),
                        tuple("d.p8", ""),
                        tuple("h1.p1", "Firm"));
        OutlineParagraph value = outline.paragraph("d.p3").orElseThrow();
        assertThat(value.row()).isEqualTo("d.t1.r1");
        assertThat(value.cell()).isEqualTo(2);
        assertThat(outline.paragraph("d.p7").orElseThrow().textBox()).isTrue();
        assertThat(outline.paragraph("d.p8").orElseThrow().picture()).isTrue();
        assertThat(outline.paragraphsOfRow("d.t1.r2")).containsExactly("d.p4", "d.p5");
        assertThat(outline.positionOf("d.p5")).isLessThan(outline.positionOf("h1.p1"));
    }

    @Test
    void aTagTakesNoHighlighterFromTheExampleItReplaced() {
        String marked = "<w:p><w:r><w:t xml:space=\"preserve\">Date: </w:t></w:r><w:r><w:rPr><w:b/>"
                + "<w:highlight w:val=\"yellow\"/></w:rPr><w:t>xx.xx.2026</w:t></w:r></w:p>";
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(marked + marked));
        DocxOutline outline = DocxOutline.of(docx);

        outline.replace("d.p1", "xx.xx.2026", "{{report.date}}");
        outline.unhighlightTags("d.p1");
        outline.finish();

        Document part = TestDocx.part(docx.write(), DocxPackage.DOCUMENT);
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "highlight").getLength()).isEqualTo(1);
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "b").getLength()).isEqualTo(2);
    }

    @Test
    void aSymbolBetweenTheWordsReplacedGoesWithThem() {
        String arrow = "<w:r><w:sym w:font=\"Symbol\" w:char=\"F0DE\"/></w:r>";
        String income = "<w:p><w:r><w:tab/><w:t>000 PLN</w:t></w:r>" + arrow + "<w:r><w:t>000 EUR</w:t></w:r>"
                + arrow + "</w:p>";
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(income));
        DocxOutline outline = DocxOutline.of(docx);

        outline.replace("d.p1", "000 PLN000 EUR", "{{package.current.total}}");
        outline.finish();

        Document part = TestDocx.part(docx.write(), DocxPackage.DOCUMENT);
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "sym").getLength()).isEqualTo(1);
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "tab").getLength()).isEqualTo(1);
    }

    @Test
    void anEditToATextBoxReachesBothItsCopies() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(TEXT_BOX));
        DocxOutline outline = DocxOutline.of(docx);

        outline.replace("d.p2", null, "{{candidate.name}}");
        outline.finish();

        assertThat(TestDocx.paragraphs(docx.write())).filteredOn(text -> text.equals("{{candidate.name}}")).hasSize(2);
    }

    @Test
    void replacesAPlaceholderWithinItsLabelOrTheWholeTextAndWrapsAParagraph() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(splitParagraph("Born: ", "xxxx") + p("") + p("Drop me")));
        DocxOutline outline = DocxOutline.of(docx);

        outline.replace("d.p1", "xxxx", "{{candidate.age}}");
        outline.replace("d.p2", null, "{{report.date}}");
        outline.prepend("d.p1", "{{#candidate.age}}");
        outline.append("d.p1", "{{/candidate.age}}");
        outline.removeParagraph("d.p3");
        outline.finish();

        assertThat(TestDocx.paragraphs(docx.write()))
                .containsExactly("{{#candidate.age}}Born: {{candidate.age}}{{/candidate.age}}", "{{report.date}}");
        assertThat(DocxOutline.of(DocxPackage.read(docx.write())).tags()).hasSize(4);
    }

    @Test
    void refusesToReplaceWhatAParagraphDoesNotSay() {
        DocxOutline outline = outlineOf(p("Name: xxx"), null);

        assertThatThrownBy(() -> outline.replace("d.p1", "yyy", "{{candidate.name}}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> outline.replace("d.p9", null, "{{candidate.name}}"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> outline.removeBlocks("p1", "d.p1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> outline.removeBlocks("x9.p1", "d.p1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSecondReplaceSkipsTheTagTheFirstWrote() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(p("PLN 000 or PLN 000 000")));
        DocxOutline outline = DocxOutline.of(docx);

        outline.replace("d.p1", "PLN 000", "{{package.current.base}}");
        outline.replace("d.p1", "PLN 000", "{{package.expected.base}}");
        outline.finish();

        assertThat(TestDocx.paragraphs(docx.write()))
                .containsExactly("{{package.current.base}} or {{package.expected.base}} 000");
        assertThatThrownBy(() -> DocxOutline.of(docx).replace("d.p1", "base", "x"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(DocxOutline.firstOutsideTags("{{a.name}} name", "name")).isEqualTo(11);
        assertThat(DocxOutline.firstOutsideTags("{{a.name}}", "name")).isEqualTo(-1);
    }

    @Test
    void aRemovedRowLeavesATableWordOpens() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(table(row(p("Only row")))));
        DocxOutline outline = DocxOutline.of(docx);

        outline.removeRow("d.t1.r1");
        outline.finish();

        DocxOutline reread = DocxOutline.of(DocxPackage.read(docx.write()));
        assertThat(reread.rows()).isEmpty();
        assertThat(reread.hasRow("d.t1.r1")).isFalse();
    }

    private static DocxOutline outlineOf(String body, String header) {
        return DocxOutline.of(DocxPackage.read(TestDocx.with(body, header)));
    }
}
