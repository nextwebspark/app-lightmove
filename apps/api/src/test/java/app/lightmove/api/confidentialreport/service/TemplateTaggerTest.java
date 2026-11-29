package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.FictionalTemplateReading.READING;
import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.core.docx.model.DocxProperties;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.model.TemplateFields;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.docx.service.DocxTemplateRenderer;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Where the tagger puts each tag in an invented firm's template, and that the tagged copy then draws a candidate. */
class TemplateTaggerTest {

    private final byte[] template = FictionalReportTemplate.docx();
    private final DocxOutline outline = DocxOutline.of(DocxPackage.read(template));
    private final TemplateMapping mapping = new TemplateMapChecks(outline).checked(READING);

    @Test
    @DisplayName("the tagged copy draws each employer, role and achievement, the rating's mark in its column")
    void theTaggedCopyDrawsACandidate() {
        byte[] tagged = TemplateTagger.tag(template, mapping);
        TemplateFields candidate = TemplateFields.builder()
                .fields("candidate", TemplateFields.builder().text("name", "Alex Morgan")
                        .text("location", "Abu Dhabi").build())
                .fields("career", TemplateFields.builder().items("employers", List.of(
                        TemplateFields.builder().text("name", "Harbourline").text("span", "2018 – Present")
                                .items("roles", List.of(TemplateFields.builder().text("title", "Finance Director")
                                        .texts("achievements", List.of("Refinanced the debt", "Halved the close"))
                                        .build()))
                                .build())).build())
                .fields("competencies", TemplateFields.builder().items("rows", List.of(
                        RatingLevelFields.levelsOf(BigDecimal.valueOf(7), mapping.rating(), "#1F2A37",
                                TemplateFields.builder().text("name", "Strategic leadership")).build())).build())
                .build();

        byte[] drawn = new DocxTemplateRenderer(Clock.systemUTC()).render(tagged, candidate, DocxProperties.NONE)
                .content();

        List<String> text = DocxOutline.of(DocxPackage.read(drawn)).paragraphs().stream()
                .map(OutlineParagraph::text).toList();
        assertThat(text).contains("Alex Morgan", "Abu Dhabi", "Harbourline", "2018 – Present", "Finance Director",
                "Refinanced the debt", "Halved the close", "Strategic leadership")
                .doesNotContain("Firstname Lastname", "Company name", "Achievement two", "Leadership", "x months");
        assertThat(text).filteredOn("X"::equals).hasSize(1);
        assertThat(String.join("|", text)).doesNotContain("{{");
    }

    @Test
    @DisplayName("the tagged copy draws on the fictional candidate with every section filled")
    void theTaggedCopyDrawsTheProbe() {
        byte[] tagged = TemplateTagger.tag(template, mapping);
        TemplateFields probe = TemplatePreviewFields.probe(mapping,
                TemplateTagger.customTags(mapping, new TemplateRanges(outline)));

        byte[] drawn = new DocxTemplateRenderer(Clock.systemUTC()).render(tagged, probe, DocxProperties.NONE)
                .content();

        List<String> text = DocxOutline.of(DocxPackage.read(drawn)).paragraphs().stream()
                .map(OutlineParagraph::text).toList();
        assertThat(text).contains("Alex Morgan", "Harbourline Holdings", "Cedarway Group")
                .anyMatch(line -> line.startsWith("Hobbies: [Written by the AI"));
    }

    @Test
    @DisplayName("a custom part gets a tag of its own, inside a repeat the item's own; one a file carried keeps it")
    void customPartsAreNamedFromTheirLabels() {
        assertThat(TemplateTagger.customTags(mapping, new TemplateRanges(outline)).values())
                .containsExactly("custom.hobbies");
        assertThat(TemplateTagger.camel("Reason for the change")).isEqualTo("reasonForTheChange");
        assertThat(TemplateTagger.camel("  ")).isEqualTo("part");
        TemplatePart carried = new TemplatePart("part-1", "d.p23", null, TemplatePartKind.NARRATIVE,
                ReportTemplateField.CUSTOM, "Why they would move", "Their reason, from the calls.",
                TemplateIfEmpty.BLANK, "Hobbies", false, List.of(), "custom.reasonForChange", true, true);
        TemplateMapping byHand = new TemplateMapping("en", List.of(), List.of(carried), List.of(), List.of(), null,
                true, false);
        assertThat(TemplateTagger.customTags(byHand, new TemplateRanges(outline)).values())
                .containsExactly("custom.reasonForChange");
    }
}
