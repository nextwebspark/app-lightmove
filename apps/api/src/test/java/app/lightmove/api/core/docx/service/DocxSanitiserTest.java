package app.lightmove.api.core.docx.service;

import static app.lightmove.api.core.docx.service.TestDocx.p;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** What a stranger's template must not carry into a client's report, and what it keeps. */
class DocxSanitiserTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void dropsCommentsTrackedChangesBoundDataAndAuthorsButKeepsTheText() {
        String body = "<w:p><w:commentRangeStart w:id=\"0\"/><w:r><w:t>Name: </w:t></w:r>"
                + "<w:ins w:id=\"1\" w:author=\"A\"><w:r><w:t>xxx</w:t></w:r></w:ins>"
                + "<w:del w:id=\"2\" w:author=\"A\"><w:r><w:delText>Jane Doe</w:delText></w:r></w:del>"
                + "<w:commentRangeEnd w:id=\"0\"/><w:r><w:commentReference w:id=\"0\"/></w:r></w:p>"
                + "<w:sdt><w:sdtPr><w:dataBinding w:xpath=\"/x\" w:storeItemID=\"{1}\"/></w:sdtPr><w:sdtContent>"
                + p("Bound value") + "</w:sdtContent></w:sdt>";
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(body));
        docx.put("word/comments.xml", "<w:comments/>".getBytes(StandardCharsets.UTF_8));
        docx.put("customXml/item1.xml", "<x>Jane Doe</x>".getBytes(StandardCharsets.UTF_8));

        DocxSanitiser.clean(docx, CLOCK);

        String document = new String(docx.part(DocxPackage.DOCUMENT).orElseThrow(), StandardCharsets.UTF_8);
        assertThat(TestDocx.paragraphs(docx.write())).containsExactly("Name: xxx", "Bound value");
        assertThat(document).doesNotContain("Jane Doe").doesNotContain("comment").doesNotContain("w:sdt")
                .doesNotContain("w:ins");
        assertThat(docx.partNames()).doesNotContain("word/comments.xml", "customXml/item1.xml");
        String core = new String(docx.part(DocxPackage.CORE_PROPERTIES).orElseThrow(), StandardCharsets.UTF_8);
        String app = new String(docx.part(DocxPackage.APP_PROPERTIES).orElseThrow(), StandardCharsets.UTF_8);
        assertThat(core).doesNotContain("Jane Doe").doesNotContain("Template Author");
        assertThat(app).doesNotContain("jane@example.com").doesNotContain("Someone");
    }

    @Test
    void dropsAnExternalTargetButKeepsAHyperlink() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(p("Text")));
        docx.put("word/_rels/document.xml.rels", ("<Relationships xmlns=\"" + DocxXml.PACKAGE_RELATIONSHIPS + "\">"
                + "<Relationship Id=\"rIdA\" Type=\"x/attachedTemplate\" Target=\"http://evil.example/t.dotm\""
                + " TargetMode=\"External\"/>"
                + "<Relationship Id=\"rIdB\" Type=\"x/hyperlink\" Target=\"https://firm.example\""
                + " TargetMode=\"External\"/>"
                + "</Relationships>").getBytes(StandardCharsets.UTF_8));

        DocxSanitiser.clean(docx, CLOCK);

        String relationships = new String(docx.part("word/_rels/document.xml.rels").orElseThrow(),
                StandardCharsets.UTF_8);
        assertThat(relationships).doesNotContain("evil.example").contains("firm.example");
    }

    @Test
    void refusesMacrosByTheirPartOrContentType() {
        DocxPackage withProject = DocxPackage.read(TestDocx.withBody(p("Text")));
        withProject.put("word/vbaProject.bin", new byte[] {1});

        assertThat(DocxSanitiser.holdsMacros(withProject)).isTrue();
        assertThat(DocxSanitiser.holdsMacros(DocxPackage.read(TestDocx.withBody(p("Text"))))).isFalse();
    }

    @Test
    void dropsAPicturesMetadataAndKeepsItsPixels() throws IOException {
        byte[] png = TestDocx.pngOf(4, 4).content();
        byte[] tagged = withTextChunk(png, "Author", "Template Author");

        byte[] cleaned = DocxSanitiser.withoutMetadata(tagged);

        assertThat(new String(cleaned, StandardCharsets.ISO_8859_1)).doesNotContain("Template Author");
        assertThat(cleaned).isEqualTo(png);
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0, 6, 'E', 'x', 'i', 'f',
                (byte) 0xFF, (byte) 0xDA, 0, 2, 9, (byte) 0xFF, (byte) 0xD9};
        assertThat(DocxSanitiser.withoutMetadata(jpeg)).containsExactly((byte) 0xFF, (byte) 0xD8, (byte) 0xFF,
                (byte) 0xDA, 0, 2, 9, (byte) 0xFF, (byte) 0xD9);
    }

    @Test
    void answersTheFontsTheTextAsksFor() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(p("Text")));
        docx.put("word/fontTable.xml", ("<w:fonts xmlns:w=\"" + DocxXml.W + "\"><w:font w:name=\"Poppins\"/>"
                + "<w:font w:name=\"Calibri\"/></w:fonts>").getBytes(StandardCharsets.UTF_8));

        assertThat(DocxSanitiser.clean(docx, CLOCK)).containsExactly("Calibri", "Poppins");
    }

    /** {@code png} with a tEXt chunk inserted after its header. */
    private static byte[] withTextChunk(byte[] png, String key, String value) throws IOException {
        byte[] data = (key + "\0" + value).getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream chunk = new ByteArrayOutputStream();
        chunk.write(new byte[] {0, 0, 0, (byte) data.length});
        chunk.write("tEXt".getBytes(StandardCharsets.US_ASCII));
        chunk.write(data);
        chunk.write(new byte[] {0, 0, 0, 0});
        int afterHeader = 8 + 12 + 13;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(png, 0, afterHeader);
        out.write(chunk.toByteArray());
        out.write(png, afterHeader, png.length - afterHeader);
        return out.toByteArray();
    }
}
