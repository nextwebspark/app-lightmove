package app.lightmove.api.core.docx.service;

import static app.lightmove.api.core.docx.service.TestDocx.p;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    void anIdRemovedInOnePartLeavesTheSameIdInAnotherAlone() {
        DocxPackage docx = DocxPackage.read(TestDocx.with(p("Text"), TestDocx.pictureParagraph("Logo")
                .replace("rIdOld", "rId1")));
        docx.put("word/_rels/settings.xml.rels", relationships("<Relationship Id=\"rId1\" Type=\"x/attachedTemplate\""
                + " Target=\"file:///templates/Firm.dotx\" TargetMode=\"External\"/>"));
        docx.put("word/settings.xml", ("<w:settings xmlns:w=\"" + DocxXml.W + "\" xmlns:r=\"" + DocxXml.R + "\">"
                + "<w:attachedTemplate r:id=\"rId1\"/><w:docVars><w:docVar w:name=\"Candidate\" w:val=\"Jane Doe\"/>"
                + "</w:docVars></w:settings>").getBytes(StandardCharsets.UTF_8));

        DocxSanitiser.clean(docx, CLOCK);

        assertThat(text(docx, "word/header1.xml")).contains("r:embed=\"rId1\"");
        assertThat(text(docx, "word/settings.xml")).doesNotContain("attachedTemplate").doesNotContain("Jane Doe");
    }

    @Test
    void dropsTheThumbnailAndCustomPropertiesAnEarlierDocumentLeft() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(p("Text")));
        docx.put("_rels/.rels", relationships("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/"
                + "officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/"
                + "metadata/thumbnail\" Target=\"docProps/thumbnail.jpeg\"/>"
                + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/"
                + "relationships/custom-properties\" Target=\"docProps/custom.xml\"/>"));
        docx.put("docProps/thumbnail.jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9});
        docx.put("docProps/custom.xml", "<Properties>Jane Doe</Properties>".getBytes(StandardCharsets.UTF_8));

        DocxSanitiser.clean(docx, CLOCK);

        assertThat(docx.partNames()).doesNotContain("docProps/thumbnail.jpeg", "docProps/custom.xml")
                .contains(DocxPackage.DOCUMENT);
        assertThat(text(docx, "_rels/.rels")).contains("officeDocument").doesNotContain("thumbnail")
                .doesNotContain("custom-properties");
    }

    @Test
    void aFieldThatFetchesOrRunsLosesItsInstructionAndKeepsWhatItShowed() {
        String fetching = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
                + "<w:r><w:instrText xml:space=\"preserve\"> INCLUDEPICTURE \"https://tracker.example/p.png\" \\d"
                + " </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>Shown</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"
                + "<w:p><w:fldSimple w:instr=\" DDEAUTO c:\\\\windows\\\\cmd.exe \"><w:r><w:t>Also shown</w:t></w:r>"
                + "</w:fldSimple></w:p>"
                + "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>";
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(fetching));

        DocxSanitiser.clean(docx, CLOCK);

        String document = text(docx, DocxPackage.DOCUMENT);
        assertThat(document).doesNotContain("INCLUDEPICTURE").doesNotContain("tracker.example")
                .doesNotContain("DDEAUTO").contains("PAGE");
        assertThat(TestDocx.paragraphs(docx.write())).containsExactly("Shown", "Also shown", "1");
    }

    @Test
    void aFieldWhoseBeginInstructionAndSeparatorShareOneRunIsStillRead() {
        String oneRun = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/><w:instrText xml:space=\"preserve\">"
                + " INCLUDEPICTURE \"http://169.254.169.254/latest\" \\d </w:instrText>"
                + "<w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>Shown</w:t></w:r>"
                + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"
                + "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/><w:instrText> DATABASE \\d \"c:\\\\x.mdb\" "
                + "</w:instrText><w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:t>Kept</w:t></w:r></w:p>";
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(oneRun));

        DocxSanitiser.clean(docx, CLOCK);

        assertThat(text(docx, DocxPackage.DOCUMENT)).doesNotContain("INCLUDEPICTURE").doesNotContain("169.254")
                .doesNotContain("DATABASE").doesNotContain("fldChar");
        assertThat(TestDocx.paragraphs(docx.write())).containsExactly("Shown", "Kept");
    }

    @Test
    void aPartIsCleanedHoweverItsNameIsCased() {
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(p("Text")));
        docx.put("Word/header1.xml", ("<w:hdr xmlns:w=\"" + DocxXml.W + "\"><w:p><w:fldSimple"
                + " w:instr=\" INCLUDETEXT &quot;http://tracker.example/h&quot; \"><w:r><w:t>Head</w:t></w:r>"
                + "</w:fldSimple></w:p></w:hdr>").getBytes(StandardCharsets.UTF_8));
        docx.put("WORD/Comments.xml", "<w:comments/>".getBytes(StandardCharsets.UTF_8));
        docx.put("CustomXML/item1.xml", "<x>Jane Doe</x>".getBytes(StandardCharsets.UTF_8));

        DocxSanitiser.clean(docx, CLOCK);

        assertThat(text(docx, "Word/header1.xml")).doesNotContain("tracker.example").contains("Head");
        assertThat(docx.partNames()).doesNotContain("WORD/Comments.xml", "CustomXML/item1.xml");
    }

    @Test
    void anEmbeddedObjectGoesWithItsRelationshipAndTheElementNamingIt() {
        String object = "<w:p><w:r><w:object><o:OLEObject xmlns:o=\"urn:schemas-microsoft-com:office:office\""
                + " r:id=\"rIdOle\" ProgID=\"Package\"/></w:object></w:r><w:r><w:t>Text</w:t></w:r></w:p>";
        DocxPackage docx = DocxPackage.read(TestDocx.withBody(object));
        docx.put("word/_rels/document.xml.rels", relationships("<Relationship Id=\"rIdOle\" Type=\"http://schemas."
                + "openxmlformats.org/officeDocument/2006/relationships/oleObject\" Target=\"stuff/oleObject1.bin\"/>"
                + "<Relationship Id=\"rIdPkg\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/"
                + "relationships/package\" Target=\"stuff/run.docm\"/>"));
        docx.put("word/stuff/oleObject1.bin", new byte[] {1});
        docx.put("word/stuff/run.docm", new byte[] {2});
        docx.put("elsewhere/orphan.bin", new byte[] {3});
        docx.put(DocxPackage.CONTENT_TYPES, text(docx, DocxPackage.CONTENT_TYPES).replace("</Types>",
                "<Override PartName=\"/elsewhere/orphan.bin\" ContentType=\"application/"
                        + "vnd.openxmlformats-officedocument.oleObject\"/></Types>").getBytes(StandardCharsets.UTF_8));

        DocxSanitiser.clean(docx, CLOCK);

        assertThat(docx.partNames()).doesNotContain("word/stuff/oleObject1.bin", "word/stuff/run.docm",
                "elsewhere/orphan.bin");
        assertThat(text(docx, "word/_rels/document.xml.rels")).doesNotContain("oleObject")
                .doesNotContain("relationships/package");
        assertThat(text(docx, DocxPackage.DOCUMENT)).doesNotContain("OLEObject").contains("Text");
        assertThat(text(docx, DocxPackage.CONTENT_TYPES)).doesNotContain("orphan.bin");
    }

    @Test
    void refusesAnActiveXControlMovedOutOfItsFolder() {
        DocxPackage moved = DocxPackage.read(TestDocx.withBody(p("Text")));
        moved.put("word/_rels/document.xml.rels", relationships("<Relationship Id=\"rId9\" Type='http://schemas."
                + "openxmlformats.org/officeDocument/2006/relationships/control' Target=\"ctl/x.xml\"/>"));
        moved.put("word/ctl/x.xml", "<ax:ocx xmlns:ax=\"urn:x\"/>".getBytes(StandardCharsets.UTF_8));
        DocxPackage declared = DocxPackage.read(TestDocx.withBody(p("Text")));
        declared.put(DocxPackage.CONTENT_TYPES, text(declared, DocxPackage.CONTENT_TYPES).replace("</Types>",
                "<Default Extension=\"ctl\" ContentType=\"application/vnd.ms-office.activeX+xml\"/></Types>")
                .getBytes(StandardCharsets.UTF_8));

        assertThat(DocxSanitiser.holdsMacros(moved)).isTrue();
        assertThat(DocxSanitiser.holdsMacros(declared)).isTrue();
    }

    @Test
    void refusesAControlSpelledWithAReferenceOrSavedAsUtf16() {
        String control = "<Relationship Id=\"rId9\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/"
                + "relationships/&#99;ontrol\" Target=\"ax/x.xml\"/>";
        DocxPackage referenced = DocxPackage.read(TestDocx.withBody(p("Text")));
        referenced.put("word/_rels/document.xml.rels", relationships(control));
        DocxPackage wide = DocxPackage.read(TestDocx.withBody(p("Text")));
        String utf16 = new String(relationships(control.replace("&#99;", "c")), StandardCharsets.UTF_8)
                .replaceFirst("<\\?xml[^>]*\\?>", "");
        wide.put("word/_rels/document.xml.rels", ("<?xml version=\"1.0\" encoding=\"UTF-16\"?>" + utf16)
                .getBytes(StandardCharsets.UTF_16));
        DocxPackage wideTypes = DocxPackage.read(TestDocx.withBody(p("Text")));
        wideTypes.put(DocxPackage.CONTENT_TYPES, text(wideTypes, DocxPackage.CONTENT_TYPES)
                .replaceFirst("<\\?xml[^>]*\\?>", "<?xml version=\"1.0\" encoding=\"UTF-16\"?>")
                .replace("</Types>", "<Default Extension=\"ctl\" ContentType=\"application/vnd.ms-office.activeX+xml\"/>"
                        + "</Types>").getBytes(StandardCharsets.UTF_16));

        assertThat(DocxSanitiser.holdsMacros(referenced)).isTrue();
        assertThat(DocxSanitiser.holdsMacros(wide)).isTrue();
        assertThat(DocxSanitiser.holdsMacros(wideTypes)).isTrue();
    }

    @Test
    void refusesARelationshipsPartOutsideARelsFolder() {
        DocxPackage stray = DocxPackage.read(TestDocx.withBody(p("Text")));
        stray.put("stray.rels", relationships(""));

        assertThatThrownBy(() -> DocxSanitiser.clean(stray, CLOCK)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesMacrosByTheirPartOrContentType() {
        DocxPackage withProject = DocxPackage.read(TestDocx.withBody(p("Text")));
        withProject.put("word/vbaProject.bin", new byte[] {1});

        assertThat(DocxSanitiser.holdsMacros(withProject)).isTrue();
        DocxPackage withControl = DocxPackage.read(TestDocx.withBody(p("Text")));
        withControl.put("word/activeX/activeX1.xml", "<ax:ocx/>".getBytes(StandardCharsets.UTF_8));
        assertThat(DocxSanitiser.holdsMacros(withControl)).isTrue();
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

    private static byte[] relationships(String inside) {
        return ("<Relationships xmlns=\"" + DocxXml.PACKAGE_RELATIONSHIPS + "\">" + inside + "</Relationships>")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static String text(DocxPackage docx, String partName) {
        return new String(docx.part(partName).orElseThrow(), StandardCharsets.UTF_8);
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
