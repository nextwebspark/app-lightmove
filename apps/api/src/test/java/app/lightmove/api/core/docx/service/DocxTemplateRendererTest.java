package app.lightmove.api.core.docx.service;

import static app.lightmove.api.core.docx.service.TestDocx.p;
import static app.lightmove.api.core.docx.service.TestDocx.paragraphs;
import static app.lightmove.api.core.docx.service.TestDocx.pictureParagraph;
import static app.lightmove.api.core.docx.service.TestDocx.row;
import static app.lightmove.api.core.docx.service.TestDocx.splitParagraph;
import static app.lightmove.api.core.docx.service.TestDocx.table;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.DocxRendering;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.model.TemplateFieldsBuilder;
import app.lightmove.api.core.docx.model.TemplateSyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class DocxTemplateRendererTest {

    private static final DocxProperties PROPERTIES = new DocxProperties("Confidential report: Alex Morgan",
            "Chief Financial Officer", "Yara Haddad", "Northwind Partners");

    private final DocxTemplateRenderer renderer =
            new DocxTemplateRenderer(Clock.fixed(Instant.parse("2026-10-04T09:00:00Z"), ZoneOffset.UTC));

    @Test
    @DisplayName("a value fills its tag however Word split it into runs, in the formatting of the run it starts in")
    void aValueFillsATagSplitAcrossRuns() {
        byte[] template = TestDocx.withBody(splitParagraph("Name: {{cand", "idate.na", "me}}."));

        byte[] filled = render(template, TemplateFields.builder()
                .fields("candidate", TemplateFields.builder().text("name", "Alex Morgan").build()).build());

        assertThat(paragraphs(filled)).containsExactly("Name: Alex Morgan.");
        Element firstRun = (Element) TestDocx.part(filled, DocxPackage.DOCUMENT).getElementsByTagNameNS(DocxXml.W, "r")
                .item(0);
        assertThat(firstRun.getTextContent()).isEqualTo("Name: Alex Morgan");
        assertThat(firstRun.getElementsByTagNameNS(DocxXml.W, "b").getLength()).isEqualTo(1);
    }

    @Test
    @DisplayName("text a value brings is printed as it is: braces in a CV are never read as a tag")
    void aValueIsNeverReadAsATag() {
        byte[] template = TestDocx.withBody(p("{{summary}} and {{secret}}"));

        byte[] filled = render(template, TemplateFields.builder()
                .text("summary", "Wrote {{secret}} templates")
                .text("secret", "kept").build());

        assertThat(paragraphs(filled)).containsExactly("Wrote {{secret}} templates and kept");
    }

    @Test
    @DisplayName("a section opened and closed in one paragraph repeats it per item, and drops it for none")
    void aParagraphSectionRepeatsTheParagraph() {
        byte[] template = TestDocx.withBody(p("Achievements") + p("{{#bullets}}• {{.}}{{/bullets}}") + p("End"));

        byte[] two = render(template, TemplateFields.builder().texts("bullets", List.of("Led the refinancing",
                "Restructured the debt")).build());
        byte[] none = render(template, TemplateFields.builder().build());

        assertThat(paragraphs(two)).containsExactly("Achievements", "• Led the refinancing", "• Restructured the debt",
                "End");
        assertThat(paragraphs(none)).containsExactly("Achievements", "End");
    }

    @Test
    @DisplayName("a section across paragraphs repeats them and the table between, and a tag alone on a line goes")
    void aSectionSpansParagraphsAndTables() {
        byte[] template = TestDocx.withBody(p("{{#employers}}{{name}}")
                + table(row(p("{{#roles}}{{dates}}"), p("{{title}}") + p("{{/roles}}")))
                + p("{{/employers}}") + p("Education"));
        TemplateFields career = TemplateFields.builder().items("employers", List.of(
                TemplateFields.builder().text("name", "Harbourline").items("roles", List.of(
                        TemplateFields.builder().text("dates", "2022 – now").text("title", "Director").build(),
                        TemplateFields.builder().text("dates", "2018 – 2022").text("title", "Head").build())).build(),
                TemplateFields.builder().text("name", "Cedarway").items("roles", List.of(
                        TemplateFields.builder().text("dates", "2013 – 2017").text("title", "VP").build())).build()))
                .build();

        byte[] filled = render(template, career);

        assertThat(paragraphs(filled)).containsExactly("Harbourline", "2022 – now", "Director", "2018 – 2022", "Head",
                "Cedarway", "2013 – 2017", "VP", "Education");
    }

    @Test
    @DisplayName("a section spanning a row's cells repeats the row; one with nothing removes it, and an empty table goes")
    void aRowSectionRepeatsTheRow() {
        byte[] template = TestDocx.withBody(table(row(p("{{#rows}}{{label}}"), p("{{value}}{{/rows}}")))
                + p("after"));

        byte[] two = render(template, TemplateFields.builder().items("rows", List.of(
                TemplateFields.builder().text("label", "Location").text("value", "Abu Dhabi").build(),
                TemplateFields.builder().text("label", "Notice").text("value", "3 months").build())).build());
        byte[] none = render(template, TemplateFields.builder().build());

        assertThat(paragraphs(two)).containsExactly("Location", "Abu Dhabi", "Notice", "3 months", "after");
        assertThat(TestDocx.part(two, DocxPackage.DOCUMENT).getElementsByTagNameNS(DocxXml.W, "tr").getLength())
                .isEqualTo(2);
        assertThat(TestDocx.part(none, DocxPackage.DOCUMENT).getElementsByTagNameNS(DocxXml.W, "tbl").getLength())
                .isZero();
        assertThat(paragraphs(none)).containsExactly("after");
    }

    @Test
    @DisplayName("a row whose every cell its sections emptied goes, so no empty bordered row prints")
    void aRowItsSectionsEmptiedGoes() {
        byte[] template = TestDocx.withBody(table(row(p("{{#hobby}}{{hobby}}{{/hobby}}")), row(p("kept"))));

        byte[] none = render(template, TemplateFields.builder().build());
        byte[] one = render(template, TemplateFields.builder().text("hobby", "Sailing").build());

        assertThat(TestDocx.part(none, DocxPackage.DOCUMENT).getElementsByTagNameNS(DocxXml.W, "tr").getLength())
                .isEqualTo(1);
        assertThat(paragraphs(none)).containsExactly("kept");
        assertThat(paragraphs(one)).containsExactly("Sailing", "kept");
    }

    @Test
    @DisplayName("a cell whose paragraphs a section removed keeps one, as Word requires")
    void aCellNeverEndsEmpty() {
        byte[] template = TestDocx.withBody(table(row(p("Remit"), p("{{#remit}}{{remit}}{{/remit}}"))));

        Document part = TestDocx.part(render(template, TemplateFields.builder().build()), DocxPackage.DOCUMENT);

        List<Element> cells = DocxXml.descendants(part.getDocumentElement(), DocxXml.W, "tc");
        assertThat(cells).hasSize(2).allSatisfy(cell ->
                assertThat(DocxXml.children(cell, DocxXml.W, "p")).hasSize(1));
    }

    @Test
    @DisplayName("an inverted section shows only where its value is missing, and a flag shows a section without text")
    void invertedSectionsAndFlags() {
        byte[] template = TestDocx.withBody(p("{{^logo}}WORDMARK{{/logo}}") + p("{{#credit}}Prepared with Uncava{{/credit}}"));

        assertThat(paragraphs(render(template, TemplateFields.builder().flag("credit", true).build())))
                .containsExactly("WORDMARK", "Prepared with Uncava");
        assertThat(paragraphs(render(template, TemplateFields.builder().flag("credit", false)
                .text("logo", "present").build()))).isEmpty();
    }

    @Test
    @DisplayName("a name the item lacks is found in the scopes around it, and blank text counts as missing")
    void namesResolveOutward() {
        byte[] template = TestDocx.withBody(p("{{#current}}Current · {{currency}}{{/current}}")
                + p("{{#expected}}Expected · {{currency}}{{/expected}}"));

        byte[] filled = render(template, TemplateFields.builder()
                .fields("pay", TemplateFields.builder().text("currency", "AED").build())
                .fields("current", TemplateFields.builder().text("currency", "AED, annual").build())
                .text("currency", "USD")
                .textOrEmpty("expected", "")
                .build());

        assertThat(paragraphs(filled)).containsExactly("Current · AED, annual");
    }

    @Test
    @DisplayName("a value's line breaks become Word line breaks, and characters XML cannot hold are dropped")
    void lineBreaksAndControlCharacters() {
        byte[] template = TestDocx.withBody(p("{{address}}"));

        byte[] filled = render(template, TemplateFields.builder().text("address", "Line one\r\nLine\u000B two\u0000")
                .build());

        Document part = TestDocx.part(filled, DocxPackage.DOCUMENT);
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "br").getLength()).isEqualTo(1);
        assertThat(paragraphs(filled)).containsExactly("Line oneLine two");
    }

    @Test
    @DisplayName("a picture is replaced by the image, fitted in its box with proportions kept; no image removes it")
    void picturesAreReplacedOrRemoved() {
        byte[] template = TestDocx.withBody(pictureParagraph("{{@logo}}") + pictureParagraph("{{@photo}}"));

        byte[] filled = render(template, TemplateFields.builder().image("logo", TestDocx.pngOf(400, 100)).build());

        DocxPackage docx = DocxPackage.read(filled);
        Document part = docx.xml(DocxPackage.DOCUMENT).orElseThrow();
        List<Element> drawings = DocxXml.descendants(part.getDocumentElement(), DocxXml.W, "drawing");
        assertThat(drawings).hasSize(1);
        Element extent = DocxXml.descendants(drawings.getFirst(), DocxXml.WP, "extent").getFirst();
        assertThat(extent.getAttribute("cx")).isEqualTo("1828800");
        assertThat(extent.getAttribute("cy")).isEqualTo("457200");
        Element blip = DocxXml.descendants(drawings.getFirst(), DocxXml.A, "blip").getFirst();
        assertThat(DocxXml.children(blip)).as("the SVG copy of the old picture").isEmpty();
        assertThat(DocxXml.descendants(drawings.getFirst(), DocxXml.A, "srcRect")).isEmpty();
        String relationship = blip.getAttributeNS(DocxXml.R, "embed");
        String relationships = new String(docx.part("word/_rels/document.xml.rels").orElseThrow(), StandardCharsets.UTF_8);
        assertThat(relationships).contains("Id=\"" + relationship + "\"").contains("Target=\"media/uncava-image-1.png\"");
        assertThat(docx.part("word/media/uncava-image-1.png")).isPresent();
        assertThat(new String(docx.part(DocxPackage.CONTENT_TYPES).orElseThrow(), StandardCharsets.UTF_8))
                .contains("Extension=\"png\"");
        assertThat(paragraphs(filled)).containsOnly("");
    }

    @Test
    @DisplayName("a picture whose value is not an image is removed and reported, as a missing one is")
    void aPictureTagOnTextIsReported() {
        DocxRendering rendering = renderer.render(TestDocx.withBody(pictureParagraph("{{@logo}}")),
                TemplateFields.builder().text("logo", "Northwind").build(), PROPERTIES);

        Document part = TestDocx.part(rendering.content(), DocxPackage.DOCUMENT);
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "drawing").getLength()).isZero();
        assertThat(rendering.unresolvedPaths()).containsExactly("logo");
    }

    @Test
    @DisplayName("a report this renderer filled can be a template: its pictures keep their files, and no id repeats")
    void aFilledReportCanBeFilledAgain() {
        byte[] first = render(TestDocx.withBody(pictureParagraph("{{@logo}}")),
                TemplateFields.builder().image("logo", TestDocx.pngOf(400, 100)).build());
        DocxPackage filled = DocxPackage.read(first);
        String body = new String(filled.part(DocxPackage.DOCUMENT).orElseThrow(), StandardCharsets.UTF_8);
        filled.put(DocxPackage.DOCUMENT, body.replace("<w:sectPr/>", pictureParagraph("{{@photo}}") + "<w:sectPr/>")
                .getBytes(StandardCharsets.UTF_8));

        byte[] second = render(filled.write(), TemplateFields.builder().image("photo", TestDocx.pngOf(50, 50)).build());

        DocxPackage again = DocxPackage.read(second);
        assertThat(again.part("word/media/uncava-image-1.png").orElseThrow())
                .isEqualTo(filled.part("word/media/uncava-image-1.png").orElseThrow());
        Document relationships = again.xml("word/_rels/document.xml.rels").orElseThrow();
        List<Element> related = DocxXml.children(relationships.getDocumentElement(), DocxXml.PACKAGE_RELATIONSHIPS,
                "Relationship");
        assertThat(related).extracting(relationship -> relationship.getAttribute("Id")).doesNotHaveDuplicates();
        assertThat(related).extracting(relationship -> relationship.getAttribute("Target"))
                .contains("media/uncava-image-1.png", "media/uncava-image-2.png");
    }

    @Test
    @DisplayName("repeated pictures get ids of their own, and copies drop Word's paragraph ids and bookmarks")
    void copiesAreGivenTheirOwnIdentity() {
        String bar = pictureParagraph("{{@.}}").replaceFirst("<w:p>", "<w:p w14:paraId=\"1A2B3C4D\">"
                + "<w:bookmarkStart w:id=\"0\" w:name=\"bar\"/><w:bookmarkEnd w:id=\"0\"/>");
        byte[] template = TestDocx.withBody(p("{{#bars}}") + bar + p("{{/bars}}"));

        byte[] filled = render(template, TemplateFields.builder().items("bars", List.of(TestDocx.pngOf(10, 1),
                TestDocx.pngOf(10, 1), TestDocx.pngOf(10, 1))).build());

        Document part = TestDocx.part(filled, DocxPackage.DOCUMENT);
        List<String> ids = DocxXml.descendants(part.getDocumentElement(), DocxXml.WP, "docPr").stream()
                .map(drawing -> drawing.getAttribute("id")).toList();
        assertThat(ids).hasSize(3).doesNotHaveDuplicates();
        assertThat(part.getElementsByTagNameNS(DocxXml.W, "bookmarkStart").getLength()).isZero();
        assertThat(new String(DocxPackage.read(filled).part(DocxPackage.DOCUMENT).orElseThrow(), StandardCharsets.UTF_8))
                .doesNotContain("paraId");
    }

    @Test
    @DisplayName("headers, footers and both copies of a text box are filled from the same values")
    void headersAndTextBoxesAreFilled() {
        String textBox = "<w:p><w:r><mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">"
                + "<mc:Choice Requires=\"wps\"><w:drawing><w:txbxContent>" + p("{{firm}}") + "</w:txbxContent>"
                + "</w:drawing></mc:Choice><mc:Fallback><w:pict><w:txbxContent>" + p("{{firm}}") + "</w:txbxContent>"
                + "</w:pict></mc:Fallback></mc:AlternateContent></w:r></w:p>";
        byte[] template = TestDocx.with(textBox, p("{{firm}} · Confidential"));

        byte[] filled = render(template, TemplateFields.builder().text("firm", "Northwind Partners").build());

        assertThat(paragraphs(filled)).containsExactly("", "Northwind Partners", "Northwind Partners");
        assertThat(paragraphs(filled, "word/header1.xml")).containsExactly("Northwind Partners · Confidential");
    }

    @Test
    @DisplayName("a tag the values do not hold is left blank and reported, never printed as a tag")
    void unresolvedTagsAreReported() {
        DocxRendering rendering = renderer.render(TestDocx.withBody(p("Born {{candidate.birthYear}}")),
                TemplateFields.builder().build(), PROPERTIES);

        assertThat(paragraphs(rendering.content())).containsExactly("Born ");
        assertThat(rendering.unresolvedPaths()).containsExactly("candidate.birthYear");
    }

    @Test
    @DisplayName("sections that do not nest, never close, or share a paragraph are the template's error, named by part")
    void malformedSectionsAreRefused() {
        TemplateFields values = TemplateFields.builder().build();

        assertThatThrownBy(() -> renderer.render(TestDocx.withBody(p("{{#a}}") + p("{{#b}}") + p("{{/a}}")
                + p("{{/b}}")), values, PROPERTIES))
                .isInstanceOf(TemplateSyntaxException.class).hasMessageContaining("word/document.xml")
                .hasMessageContaining("{{/a}} closes {{#b}}");
        assertThatThrownBy(() -> renderer.render(TestDocx.withBody(p("{{#a}}")), values, PROPERTIES))
                .isInstanceOf(TemplateSyntaxException.class).hasMessageContaining("{{#a}} is never closed");
        assertThatThrownBy(() -> renderer.render(TestDocx.withBody(p("{{/a}}")), values, PROPERTIES))
                .isInstanceOf(TemplateSyntaxException.class).hasMessageContaining("closes no section");
        assertThatThrownBy(() -> renderer.render(TestDocx.withBody(p("{{#a}}x{{/a}} {{#b}}y{{/b}}")), values,
                PROPERTIES))
                .isInstanceOf(TemplateSyntaxException.class).hasMessageContaining("shares its paragraph");
    }

    @Test
    @DisplayName("a section opened again inside itself, or sections nested to copy without end, are refused")
    void sectionsThatMultiplyWithoutEndAreRefused() {
        TemplateFields item = TemplateFields.builder().build();
        TemplateFieldsBuilder lists = TemplateFields.builder();
        for (String name : List.of("a", "b", "c", "d", "e")) {
            lists.items(name, Collections.nCopies(30, item));
        }
        TemplateFields values = lists.build();

        assertThatThrownBy(() -> renderer.render(TestDocx.withBody(p("{{#a}}") + p("{{#a}}") + p("x") + p("{{/a}}")
                + p("{{/a}}")), values, PROPERTIES))
                .isInstanceOf(TemplateSyntaxException.class).hasMessageContaining("opens again inside its own section");
        assertThatThrownBy(() -> renderer.render(TestDocx.withBody(p("{{#a}}") + p("{{#b}}") + p("{{#c}}")
                + p("{{#d}}") + p("{{#e}}") + p("x") + p("{{/e}}") + p("{{/d}}") + p("{{/c}}") + p("{{/b}}")
                + p("{{/a}}")), values, PROPERTIES))
                .isInstanceOf(TemplateSyntaxException.class).hasMessageContaining("copy more than");
    }

    @Test
    @DisplayName("the template's author, keywords, hyperlink list and company are replaced by the report's")
    void propertiesAreRewritten() {
        byte[] filled = render(TestDocx.withBody(p("x")), TemplateFields.builder().build());

        String core = new String(DocxPackage.read(filled).part(DocxPackage.CORE_PROPERTIES).orElseThrow(),
                StandardCharsets.UTF_8);
        String app = new String(DocxPackage.read(filled).part(DocxPackage.APP_PROPERTIES).orElseThrow(),
                StandardCharsets.UTF_8);
        assertThat(core).contains("Confidential report: Alex Morgan", "Yara Haddad", "2026-10-04T09:00:00Z")
                .doesNotContain("Template Author", "Jane Doe");
        assertThat(app).contains("<Company>Northwind Partners</Company>")
                .doesNotContain("Template Author", "Manager", "HLinks", "jane@example.com");
    }

    private byte[] render(byte[] template, TemplateFields values) {
        DocxRendering rendering = renderer.render(template, values, PROPERTIES);
        return rendering.content();
    }
}
