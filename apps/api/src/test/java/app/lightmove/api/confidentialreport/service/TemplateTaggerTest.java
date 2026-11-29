package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.RatingStyle;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelAnswer;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelPart;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRating;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRepeat;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelSection;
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

/**
 * An invented firm's template read and tagged: what the checks keep of a reading, where the tagger puts each tag, and
 * that the tagged copy then draws a candidate the way the template lays them out.
 */
class TemplateTaggerTest {

    static final ModelAnswer READING = new ModelAnswer("en",
            List.of(new ModelSection("CANDIDATE REPORT", "d.p1"), new ModelSection("CAREER", "d.p12"),
                    new ModelSection("MOTIVATION", "d.p21"), new ModelSection("COMPETENCIES", "d.p24")),
            List.of(part("d.p3", null, "value", "candidate.name", "Name", true),
                    new ModelPart("d.p5", null, "value", "candidate.age", null, null, "Born", false, "notDisclosed",
                            List.of(), true),
                    part("d.p7", null, "value", "candidate.location", "Location", true),
                    part("d.p9", null, "value", "candidate.noticePeriod", "Notice period", true),
                    part("d.p11", null, "value", "package.current.total", "Current package", false),
                    part("d.p13", null, "value", "career.employers.span", "Dates", true),
                    part("d.p14", null, "value", "career.employers.name", "Company", true),
                    part("d.p16", null, "value", "career.employers.roles.title", "Job title", true),
                    new ModelPart("d.p18", null, "list", "career.employers.roles.achievements", null, null,
                            "Achievements", true, "hide", List.of("d.p20"), true),
                    new ModelPart("d.p22", null, "narrative", "evaluation.motivation", null, null, "Motivation", true,
                            "hide", List.of(), true),
                    new ModelPart("d.p23", "xxx", "narrative", "custom", "Hobbies",
                            "The candidate's hobbies, in a few words.", "Hobbies", true, "hide", List.of(), false),
                    part("d.p999", null, "value", "candidate.name", "Nowhere", true),
                    part("d.p7", "Nairobi", "value", "candidate.location", "Not there", true)),
            List.of(new ModelRepeat("career.employers", "d.t2.r1", "d.t2.r4", true),
                    new ModelRepeat("career.employers.roles", "d.t2.r2", "d.t2.r3", true),
                    new ModelRepeat("education.schools", "d.t9.r1", "d.t9.r2", true)),
            List.of(),
            new ModelRating("d.t3.r2", "d.t3.r4", 1, List.of(2, 3, 4, 5, 6), "columnMark", "X",
                    List.of("Low", "", "", "", "High"), true, false));

    private final byte[] template = FictionalReportTemplate.docx();
    private final DocxOutline outline = DocxOutline.of(DocxPackage.read(template));

    @Test
    @DisplayName("the checks keep what is in the template and fits, and flag what the reading was unsure of")
    void theChecksKeepWhatHolds() {
        TemplateMapping mapping = new TemplateMapChecks(outline).checked(READING);

        assertThat(mapping.parts()).extracting(TemplatePart::paragraph).doesNotContain("d.p999")
                .containsOnlyOnce("d.p7");
        assertThat(mapping.repeats()).extracting(repeat -> repeat.field().value())
                .containsExactly("career.employers", "career.employers.roles");
        assertThat(mapping.rating()).isNotNull();
        assertThat(mapping.rating().bands()).extracting(Object::toString).containsExactly("2.0", "4.0", "6.0", "8.0");
        TemplatePart age = mapping.parts().stream().filter(part -> part.paragraph().equals("d.p5")).findFirst()
                .orElseThrow();
        assertThat(age.field()).isEqualTo(ReportTemplateField.CANDIDATE_AGE);
        assertThat(age.ifEmpty()).isEqualTo(TemplateIfEmpty.NOT_DISCLOSED);
        assertThat(mapping.unconfirmed()).isEqualTo(3);
        assertThat(mapping.sections()).hasSize(4);
    }

    @Test
    @DisplayName("a part asking a person's age, written as anything but its field, is held to the field")
    void aSensitiveAskIsNeverWritten() {
        ModelAnswer written = new ModelAnswer("en", List.of(), List.of(new ModelPart("d.p5", null, "narrative",
                "custom", "Born", "Estimate the year of birth from the graduation year", "Born", false, null,
                List.of(), true)), List.of(), List.of(), null);

        TemplatePart born = new TemplateMapChecks(outline).checked(written).parts().getFirst();

        assertThat(born.field()).isEqualTo(ReportTemplateField.CANDIDATE_AGE);
        assertThat(born.kind()).isEqualTo(TemplatePartKind.VALUE);
        assertThat(born.instruction()).isNull();
        assertThat(born.sure()).isFalse();
    }

    @Test
    @DisplayName("the tagged copy draws each employer, role and achievement, the rating's mark in its column")
    void theTaggedCopyDrawsACandidate() {
        TemplateMapping mapping = new TemplateMapChecks(outline).checked(READING);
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
                        TemplatePreviewFields.levelsOf(BigDecimal.valueOf(7), mapping.rating(), "#1F2A37",
                                TemplateFields.builder().text("name", "Strategic leadership")).build())).build())
                .build();

        byte[] drawn = new DocxTemplateRenderer(Clock.systemUTC()).render(tagged, candidate,
                new DocxProperties("", "", "", "")).content();

        List<String> text = DocxOutline.of(DocxPackage.read(drawn)).paragraphs().stream()
                .map(OutlineParagraph::text).toList();
        assertThat(text).contains("Alex Morgan", "Abu Dhabi", "Harbourline", "2018 – Present", "Finance Director",
                "Refinanced the debt", "Halved the close", "Strategic leadership")
                .doesNotContain("Firstname Lastname", "Company name", "Achievement two", "Leadership", "x months");
        assertThat(text).filteredOn("X"::equals).hasSize(1);
        assertThat(String.join("|", text)).doesNotContain("{{");
    }

    @Test
    @DisplayName("a part written to an instruction gets a tag of its own, inside a repeat the item's own")
    void customPartsAreNamedFromTheirLabels() {
        TemplateMapping mapping = new TemplateMapChecks(outline).checked(READING);

        assertThat(TemplateTagger.customTags(mapping, new TemplateRanges(outline)).values())
                .containsExactly("custom.hobbies");
        assertThat(TemplateTagger.camel("Reason for the change")).isEqualTo("reasonForTheChange");
        assertThat(TemplateTagger.camel("  ")).isEqualTo("part");
        assertThat(RatingStyle.COLUMN_MARK.value()).isEqualTo("columnMark");
    }

    private static ModelPart part(String paragraph, String replace, String kind, String field, String asks,
                                  boolean sure) {
        return new ModelPart(paragraph, replace, kind, field, null, null, asks, false, null, List.of(), sure);
    }
}
