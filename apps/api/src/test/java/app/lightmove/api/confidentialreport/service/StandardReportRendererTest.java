package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportAccent;
import app.lightmove.api.confidentialreport.constant.ReportLabel;
import app.lightmove.api.confidentialreport.constant.ReportLogoKind;
import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportBranding;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportFact;
import app.lightmove.api.confidentialreport.model.ReportLogo;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.DocxRendering;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import app.lightmove.api.core.docx.service.DocxXml;
import app.lightmove.api.core.storage.model.EncodedImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

/** The Standard template as a report fills it: every part drawn, nothing left as a tag, the branding applied. */
class StandardReportRendererTest {

    private static final ReportConsultant CONSULTANT = new ReportConsultant("Yara Haddad", "Head of Executive Search",
            "yara@example.com", "+971 4 555 0142");
    private static final ConfidentialReport FULL = SampleConfidentialReport.of(LocalDate.of(2026, 10, 4),
            "Business unit", CONSULTANT);

    private final StandardReportTemplate template = new StandardReportTemplate(ReportLabels.shipped());
    private final DocxTemplateRenderer docx = new DocxTemplateRenderer(Clock.systemUTC());
    private final StandardReportRenderer renderer = new StandardReportRenderer(template, docx, ReportLabels.shipped());

    @Test
    @DisplayName("a full report fills every section, cover to consultant, with no tag left and none unresolved")
    void aFullReportFillsEveryPart() throws Exception {
        DocxRendering rendering = renderedWithFields(FULL, branding(ReportLogo.NONE, ReportAccent.DEFAULT, true));

        assertThat(rendering.unresolvedPaths()).isEmpty();
        String text = allText(rendering.content());
        assertThat(text).contains("Alex Morgan", "Candidate for Chief Financial Officer", "4 October 2026",
                "Candidate details", "Package", "Career summary", "Education and training", "Evaluation",
                "Competency assessment", "Consultant contact", "Prepared with Uncava", "1,450,000", "3,600,000",
                "4,000,000", "70.2", "42.0", "Head of Executive Search, Northwind Partners", "Group Finance",
                "Business unit");
        assertThat(text).doesNotContain("{{", "}}");
        try (XWPFDocument opened = new XWPFDocument(new ByteArrayInputStream(rendering.content()))) {
            assertThat(opened.getParagraphs()).isNotEmpty();
        }
    }

    @Test
    @DisplayName("a thin record leaves out the sections it has nothing for, rather than drawing them empty")
    void aThinRecordDropsEmptySections() {
        ConfidentialReport thin = new ConfidentialReport(LocalDate.of(2026, 10, 4),
                new ReportPosition("Chief Financial Officer", "Client", null), new ReportConsultant("Yara Haddad",
                null, null, null), "Alex Morgan",
                List.of(new ReportFact(DraftFieldKey.LOCATION, "Abu Dhabi"), new ReportFact(DraftFieldKey.NATIONALITY, " ")),
                null, FULL.career(), List.of(), List.of(), null, null);

        DocxRendering rendering = renderedWithFields(thin, branding(ReportLogo.NONE, ReportAccent.DEFAULT, true));

        String text = allText(rendering.content());
        assertThat(rendering.unresolvedPaths()).isEmpty();
        assertThat(text).contains("Candidate details", "Location", "Career summary", "Harbourline Holdings")
                .doesNotContain("Nationality", "Package", "Education and training", "Evaluation",
                        "Competency assessment", "Head of Executive Search", "{{");
        assertThat(text).contains("Prepared for the Chief Financial Officer appointment only");
    }

    @Test
    @DisplayName("the cover shows the candidate's photo above the label when one is on file, and none without")
    void theCoverShowsThePhotoOnlyWhenThereIsOne() {
        ConfidentialReport withoutPhoto = new ConfidentialReport(FULL.date(), FULL.position(), FULL.consultant(),
                FULL.candidateName(), FULL.details(), FULL.pay(), FULL.career(), FULL.education(), FULL.training(),
                FULL.evaluation(), FULL.competencies(), FULL.written(), null);
        ReportBranding branding = branding(ReportLogo.NONE, ReportAccent.DEFAULT, true);

        DocxPackage withPhoto = DocxPackage.read(renderer.render(FULL, branding));
        DocxPackage without = DocxPackage.read(renderer.render(withoutPhoto, branding));

        assertThat(pictureNames(withPhoto)).contains("Photo");
        assertThat(pictureNames(without)).doesNotContain("Photo");
        assertThat(bodyParagraphs(withPhoto)).containsOnlyOnce("Confidential report");
        assertThat(bodyParagraphs(without)).containsOnlyOnce("Confidential report");
        assertThat(bodyParagraphs(withPhoto).indexOf("Confidential report"))
                .isLessThan(bodyParagraphs(withPhoto).indexOf("Alex Morgan"));
    }

    @Test
    @DisplayName("the accent colour replaces the default everywhere the template draws it")
    void theAccentIsApplied() {
        byte[] branded = template.branded("#0F5C63");

        DocxPackage parts = DocxPackage.read(branded);
        for (String part : List.of(DocxPackage.DOCUMENT, "word/styles.xml", "word/numbering.xml")) {
            String xml = new String(parts.part(part).orElseThrow(), StandardCharsets.UTF_8);
            assertThat(xml).as(part).doesNotContain("\"1F2A37\"");
        }
        assertThat(new String(parts.part("word/styles.xml").orElseThrow(), StandardCharsets.UTF_8))
                .contains("\"0F5C63\"");
    }

    @Test
    @DisplayName("the credit line is on the last page by default and gone when switched off")
    void theCreditLineFollowsTheSwitch() {
        assertThat(allText(renderer.render(FULL, branding(ReportLogo.NONE, ReportAccent.DEFAULT, true))))
                .contains("Prepared with Uncava");
        assertThat(allText(renderer.render(FULL, branding(ReportLogo.NONE, ReportAccent.DEFAULT, false))))
                .doesNotContain("Prepared with Uncava");
    }

    @Test
    @DisplayName("a print logo stands alone, a workspace logo sits beside the name, and none sets the name as a wordmark")
    void eachLogoKindDrawsItsOwnHeader() throws Exception {
        EncodedImage wide = png(1800, 600);
        EncodedImage square = png(160, 160);

        List<String> printed = headerLines(renderer.render(FULL, branding(new ReportLogo(ReportLogoKind.PRINT, wide),
                ReportAccent.DEFAULT, true)));
        List<String> beside = headerLines(renderer.render(FULL, branding(new ReportLogo(ReportLogoKind.WORKSPACE,
                square), ReportAccent.DEFAULT, true)));
        List<String> wordmark = headerLines(renderer.render(FULL, branding(ReportLogo.NONE, ReportAccent.DEFAULT, true)));

        assertThat(printed).containsExactly("Confidential");
        assertThat(beside).containsExactly("  Northwind PartnersConfidential");
        assertThat(wordmark).containsExactly("Northwind PartnersConfidential");
        DocxPackage withLogo = DocxPackage.read(renderer.render(FULL, branding(new ReportLogo(ReportLogoKind.PRINT,
                wide), ReportAccent.DEFAULT, true)));
        assertThat(withLogo.partNames()).anyMatch(name -> name.startsWith("word/media/uncava-image-"));
    }

    @Test
    @DisplayName("the starting point keeps every tag for an admin to work from, without the credit line")
    void theStartingPointIsTaggedWithoutTheCreditLine() {
        String text = allText(template.startingPoint("#0F5C63"));

        assertThat(text).contains("{{candidate.name}}", "{{#details}}", "{{@firm.printLogo}}")
                .doesNotContain("Prepared with Uncava", "report.creditLine");
    }

    @Test
    @DisplayName("a reworded label is drawn wherever the report puts it: a heading, a page header, a row and the notice")
    void rewordedLabelsAreDrawn() {
        Map<ReportLabel, String> edits = Map.of(
                ReportLabel.DETAILS_HEADING, "Profile",
                ReportLabel.COVER_CANDIDATE_FOR, "Shortlisted for {positionTitle}",
                ReportLabel.PAGE_CONFIDENTIAL, "Strictly confidential",
                ReportLabel.DETAIL_LOCATION, "Based in",
                ReportLabel.NOTICE_FOR_CLIENT, "For {clientName} and the {positionTitle} appointment only.");
        ReportLabels edited = label -> edits.getOrDefault(label, label.shippedText());
        StandardReportRenderer reworded = new StandardReportRenderer(new StandardReportTemplate(edited), docx, edited);

        byte[] report = reworded.render(FULL, branding(ReportLogo.NONE, ReportAccent.DEFAULT, true));

        assertThat(allText(report)).contains("Profile", "Shortlisted for Chief Financial Officer", "Based in",
                        "For Group Finance and the Chief Financial Officer appointment only.")
                .doesNotContain("Candidate details", "Candidate for", "{{", "}}");
        assertThat(headerLines(report)).containsExactly("Northwind PartnersStrictly confidential");
    }

    @Test
    @DisplayName("every label the Standard template draws is a whole run of it, every copy reworded by one edit")
    void everyTemplateLabelIsARunOfTheTemplate() {
        ReportLabels marked = label -> "[" + label.ordinal() + "]";

        String text = allText(new StandardReportTemplate(marked).startingPoint(ReportAccent.DEFAULT));

        for (ReportLabel label : ReportLabel.values()) {
            if (label.inStandardTemplate()) {
                assertThat(text).as(label.key()).contains("[" + label.ordinal() + "]")
                        .doesNotContain(StandardReportTemplate.runOf(label.shippedText()));
            }
        }
    }

    @Test
    @DisplayName("with no label edited the Standard template is drawn from the shipped parts byte for byte")
    void anUneditedTemplateIsTheShippedOne() {
        DocxPackage branded = DocxPackage.read(template.branded(ReportAccent.DEFAULT));
        DocxPackage shipped = DocxPackage.read(template.shipped());

        assertThat(branded.partNames()).isEqualTo(shipped.partNames());
        for (String part : shipped.partNames()) {
            assertThat(branded.part(part).orElseThrow()).as(part).isEqualTo(shipped.part(part).orElseThrow());
        }
    }

    private DocxRendering renderedWithFields(ConfidentialReport report, ReportBranding branding) {
        return docx.render(template.branded(branding.accentColour()), StandardReportFields.of(report, branding, ReportLabels.shipped()),
                new DocxProperties("Confidential report", "Chief Financial Officer", "Yara Haddad", "Northwind"));
    }

    private static ReportBranding branding(ReportLogo logo, String accent, boolean creditLine) {
        return new ReportBranding("Northwind Partners", logo, accent, creditLine);
    }

    /** Every part's paragraphs' text, body, headers and footers. */
    private static String allText(byte[] document) {
        DocxPackage parts = DocxPackage.read(document);
        StringBuilder text = new StringBuilder();
        for (String name : parts.templatedParts()) {
            for (Element paragraph : DocxXml.descendants(parts.xml(name).orElseThrow().getDocumentElement(), DocxXml.W,
                    "p")) {
                for (Element run : DocxXml.descendants(paragraph, DocxXml.W, "t")) {
                    text.append(run.getTextContent());
                }
                text.append('\n');
            }
        }
        return text.toString();
    }

    private static List<String> pictureNames(DocxPackage parts) {
        return DocxXml.descendants(parts.xml(DocxPackage.DOCUMENT).orElseThrow().getDocumentElement(), DocxXml.WP,
                "docPr").stream().map(picture -> picture.getAttribute("name")).toList();
    }

    private static List<String> bodyParagraphs(DocxPackage parts) {
        List<String> paragraphs = new ArrayList<>();
        for (Element paragraph : DocxXml.descendants(parts.xml(DocxPackage.DOCUMENT).orElseThrow()
                .getDocumentElement(), DocxXml.W, "p")) {
            StringBuilder line = new StringBuilder();
            DocxXml.descendants(paragraph, DocxXml.W, "t").forEach(run -> line.append(run.getTextContent()));
            paragraphs.add(line.toString());
        }
        return paragraphs;
    }

    private static List<String> headerLines(byte[] document) {
        List<String> lines = new ArrayList<>();
        for (Element paragraph : DocxXml.descendants(DocxPackage.read(document).xml("word/header1.xml").orElseThrow()
                .getDocumentElement(), DocxXml.W, "p")) {
            StringBuilder line = new StringBuilder();
            DocxXml.descendants(paragraph, DocxXml.W, "t").forEach(run -> line.append(run.getTextContent()));
            lines.add(line.toString());
        }
        return lines;
    }

    private static EncodedImage png(int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
        return new EncodedImage(out.toByteArray(), "image/png", width, height);
    }
}
