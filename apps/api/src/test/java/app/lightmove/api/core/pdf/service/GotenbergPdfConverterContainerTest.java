package app.lightmove.api.core.pdf.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.config.PdfConverterSettings;
import app.lightmove.api.core.storage.constant.DocumentFormat;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
 * The converter image itself ({@code ops/pdf-converter}), built and started: its flags boot, and Word documents come back
 * as PDFs set in the fonts they name. Builds the image and fetches its fonts, so it runs only on request:
 * {@code ./mvnw test -Dgroups=pdf-converter -DexcludedGroups= -Dtest=GotenbergPdfConverterContainerTest}.
 */
@Tag("pdf-converter")
@Testcontainers
class GotenbergPdfConverterContainerTest {

    private static final int GOTENBERG_PORT = 3000;

    @Container
    private static final GenericContainer<?> CONVERTER = new GenericContainer<>(
            new ImageFromDockerfile("uncava-pdf-converter-test", true)
                    .withFileFromPath(".", Path.of("..", "..", "ops", "pdf-converter"))
                    .withBuildArg("GOTENBERG_IMAGE", "gotenberg/gotenberg:9.10.3-libreoffice"))
            .withExposedPorts(GOTENBERG_PORT)
            .waitingFor(Wait.forHttp("/health").forPort(GOTENBERG_PORT).withStartupTimeout(Duration.ofMinutes(3)));

    @Test
    @DisplayName("a Word document in Poppins comes back a one-page PDF of its text, with Poppins embedded")
    void aTemplateFontIsEmbedded() throws IOException {
        byte[] pdf = converter().toPdf(docxIn("Poppins", "Confidential report for the Group CFO"), DocumentFormat.DOCX);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(new PDFTextStripper().getText(document)).contains("Confidential report for the Group CFO");
            assertThat(fontsIn(document)).anyMatch(font -> font.contains("Poppins"));
        }
    }

    @Test
    @DisplayName("a Word document in Calibri is set in Carlito, whose metrics keep its layout")
    void calibriIsSetInCarlito() throws IOException {
        byte[] pdf = converter().toPdf(docxIn("Calibri", "Career summary"), DocumentFormat.DOCX);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(fontsIn(document)).anyMatch(font -> font.contains("Carlito"));
        }
    }

    private static GotenbergPdfConverter converter() {
        return new GotenbergPdfConverter(new PdfConverterSettings(
                "http://" + CONVERTER.getHost() + ":" + CONVERTER.getMappedPort(GOTENBERG_PORT), null,
                Duration.ofSeconds(5), Duration.ofSeconds(60), DataSize.ofMegabytes(20), DataSize.ofMegabytes(50)),
                null);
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
