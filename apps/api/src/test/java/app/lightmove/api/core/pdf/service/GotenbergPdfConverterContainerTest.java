package app.lightmove.api.core.pdf.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.config.PdfConverterSettings;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The converter image itself ({@code ops/pdf-converter}), built and started: its flags boot, Word documents come back
 * as PDFs set in the fonts they name, and nothing a document links to is fetched. Builds the image and fetches its
 * fonts, so it runs only on request:
 * {@code ./mvnw test -Dgroups=pdf-converter -DexcludedGroups= -Dtest=GotenbergPdfConverterContainerTest}.
 */
@Tag("pdf-converter")
@Testcontainers
class GotenbergPdfConverterContainerTest {

    private static final int GOTENBERG_PORT = 3000;

    /** What any document makes the converter ask for; reachable from inside the container, which the test proves. */
    private static final List<String> FETCHED = new CopyOnWriteArrayList<>();
    private static final HttpServer LISTENER = listener();

    @Container
    private static final GenericContainer<?> CONVERTER = new GenericContainer<>(
            new ImageFromDockerfile("uncava-pdf-converter-test", true)
                    .withFileFromPath(".", Path.of("..", "..", "ops", "pdf-converter"))
                    .withBuildArg("GOTENBERG_IMAGE", "gotenberg/gotenberg:9.10.3-libreoffice"
                            + "@sha256:bf3efd63f83fa2ae3f9a8b422aca28984f696a31df94d3159059a1d2c296cc99"))
            .withExposedPorts(GOTENBERG_PORT)
            .waitingFor(Wait.forHttp("/health").forPort(GOTENBERG_PORT).withStartupTimeout(Duration.ofMinutes(3)));

    @Test
    @DisplayName("a Word document in Poppins comes back a one-page PDF of its text, with Poppins embedded")
    void aTemplateFontIsEmbedded() throws IOException {
        byte[] pdf = converter().toPdf(new ByteArrayInputStream(docxIn("Poppins", "Confidential report for the Group CFO")),
                DocumentFormat.DOCX);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(new PDFTextStripper().getText(document)).contains("Confidential report for the Group CFO");
            assertThat(fontsIn(document)).anyMatch(font -> font.contains("Poppins"));
        }
    }

    @Test
    @DisplayName("a Word document in Calibri is set in Carlito, whose metrics keep its layout")
    void calibriIsSetInCarlito() throws IOException {
        byte[] pdf = converter().toPdf(new ByteArrayInputStream(docxIn("Calibri", "Career summary")),
                DocumentFormat.DOCX);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(fontsIn(document)).anyMatch(font -> font.contains("Carlito"));
        }
    }

    @Test
    @DisplayName("a linked image, an INCLUDEPICTURE or INCLUDETEXT field or a linked section is never fetched")
    void nothingADocumentLinksToIsFetched() throws Exception {
        String listener = "http://host.testcontainers.internal:" + LISTENER.getAddress().getPort();
        CONVERTER.execInContainer("curl", "-s", "-o", "/dev/null", listener + "/reachable");
        assertThat(FETCHED).as("the container reaches the listener").containsExactly("/reachable");

        String fromDocx = textOf(converter().toPdf(new ByteArrayInputStream(linkingDocx(listener)), DocumentFormat.DOCX));
        String fromOdt = textOf(converter().toPdf(new ByteArrayInputStream(linkingOdt(listener)), DocumentFormat.ODT));
        String fromRtf = textOf(converter().toPdf(new ByteArrayInputStream(linkingRtf(listener)), DocumentFormat.RTF));

        assertThat(FETCHED).containsExactly("/reachable");
        assertThat(fromDocx).contains("Before the links.", "After the links.").doesNotContain("root:");
        assertThat(fromOdt).contains("Before the links.", "After the links.");
        assertThat(fromRtf).contains("Before the links.", "After the links.").doesNotContain("root:");
    }

    private static GotenbergPdfConverter converter() {
        return new GotenbergPdfConverter(new PdfConverterSettings(
                "http://" + CONVERTER.getHost() + ":" + CONVERTER.getMappedPort(GOTENBERG_PORT), null,
                Duration.ofSeconds(5), Duration.ofSeconds(60), DataSize.ofMegabytes(30), 4), null);
    }

    private static HttpServer listener() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                FETCHED.add(exchange.getRequestURI().getPath());
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
            });
            server.start();
            org.testcontainers.Testcontainers.exposeHostPorts(server.getAddress().getPort());
            return server;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** An external image relationship, both kinds of INCLUDEPICTURE field and INCLUDETEXT over HTTP and from disk. */
    private static byte[] linkingDocx(String listener) throws IOException {
        String document = """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                 xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                 xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                 xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                 xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><w:body>
                <w:p><w:r><w:t>Before the links.</w:t></w:r></w:p>
                <w:p><w:r><w:drawing><wp:inline><wp:extent cx="952500" cy="952500"/><wp:docPr id="1" name="Linked"/>
                <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic>
                <pic:nvPicPr><pic:cNvPr id="1" name="Linked"/><pic:cNvPicPr/></pic:nvPicPr>
                <pic:blipFill><a:blip r:link="rIdLinked"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>
                <pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="952500" cy="952500"/></a:xfrm>
                <a:prstGeom prst="rect"/></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>
                <w:p><w:fldSimple w:instr=' INCLUDEPICTURE "%1$s/include-picture.png" \\d '><w:r><w:t>[picture]</w:t></w:r></w:fldSimple></w:p>
                <w:p><w:fldSimple w:instr=' INCLUDETEXT "%1$s/include-text.txt" '><w:r><w:t>[text]</w:t></w:r></w:fldSimple></w:p>
                <w:p><w:fldSimple w:instr=' INCLUDETEXT "/etc/passwd" '><w:r><w:t>[file]</w:t></w:r></w:fldSimple></w:p>
                <w:p><w:r><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:instrText xml:space="preserve"> INCLUDEPICTURE "%1$s/complex-field.png" \\d </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r><w:r><w:t>[complex]</w:t></w:r><w:r><w:fldChar w:fldCharType="end"/></w:r></w:p>
                <w:p><w:r><w:t>After the links.</w:t></w:r></w:p>
                </w:body></w:document>""".formatted(listener);
        return zip(
                "[Content_Types].xml", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                        <Default Extension="xml" ContentType="application/xml"/>
                        <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                        </Types>""",
                "_rels/.rels", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                        </Relationships>""",
                "word/_rels/document.xml.rels", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                        <Relationship Id="rIdLinked" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="%s/linked-image.png" TargetMode="External"/>
                        </Relationships>""".formatted(listener),
                "word/document.xml", document);
    }

    private static byte[] linkingOdt(String listener) throws IOException {
        return zip(
                "mimetype", "application/vnd.oasis.opendocument.text",
                "content.xml", """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                         xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                         xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
                         xmlns:xlink="http://www.w3.org/1999/xlink"
                         xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0" office:version="1.3">
                        <office:body><office:text>
                        <text:p>Before the links.</text:p>
                        <text:p><draw:frame draw:name="Linked" svg:width="2cm" svg:height="2cm"><draw:image xlink:href="%1$s/odt-image.png" xlink:type="simple" xlink:show="embed" xlink:actuate="onLoad"/></draw:frame></text:p>
                        <text:section text:name="Linked"><text:section-source xlink:href="%1$s/odt-section.odt" xlink:type="simple"/></text:section>
                        <text:p>After the links.</text:p>
                        </office:text></office:body></office:document-content>""".formatted(listener),
                "META-INF/manifest.xml", """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.3">
                        <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
                        <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
                        </manifest:manifest>""");
    }

    private static byte[] linkingRtf(String listener) {
        return ("{\\rtf1\\ansi Before the links.\\par"
                + "{\\field{\\*\\fldinst INCLUDEPICTURE \"" + listener + "/rtf-picture.png\" \\\\d}{\\fldrslt [picture]}}\\par"
                + "{\\field{\\*\\fldinst INCLUDETEXT \"/etc/passwd\"}{\\fldrslt [file]}}\\par"
                + " After the links.\\par}").getBytes(StandardCharsets.US_ASCII);
    }

    /** Entries in the order given, the first stored: ODF wants its {@code mimetype} first and uncompressed. */
    private static byte[] zip(String... namesAndContents) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < namesAndContents.length; i += 2) {
                byte[] content = namesAndContents[i + 1].getBytes(StandardCharsets.UTF_8);
                ZipEntry entry = new ZipEntry(namesAndContents[i]);
                if (i == 0) {
                    CRC32 crc = new CRC32();
                    crc.update(content);
                    entry.setMethod(ZipEntry.STORED);
                    entry.setSize(content.length);
                    entry.setCrc(crc.getValue());
                }
                zip.putNextEntry(entry);
                zip.write(content);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static String textOf(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static byte[] docxIn(String font, String text) throws IOException {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFRun run = document.createParagraph().createRun();
            run.setFontFamily(font);
            run.setText(text);
            document.write(out);
            return out.toByteArray();
        }
    }

    private static List<String> fontsIn(PDDocument document) throws IOException {
        List<String> fonts = new ArrayList<>();
        for (PDPage page : document.getPages()) {
            for (COSName name : page.getResources().getFontNames()) {
                fonts.add(page.getResources().getFont(name).getName());
            }
        }
        return fonts;
    }
}
