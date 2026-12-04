package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.FictionalTemplateReading.READING;
import static app.lightmove.api.confidentialreport.service.FictionalTemplateReading.part;
import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplateLeftoverDecision;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateChoiceOption;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelAnswer;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRepeat;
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
        TemplateFields probe = TemplateReportFields.probe(mapping,
                TemplateTagger.customTags(mapping, TemplateRanges.of(outline)));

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
        assertThat(TemplateTagger.customTags(mapping, TemplateRanges.of(outline)).values())
                .containsExactly("custom.hobbies");
        assertThat(TemplateTagger.camel("Reason for the change")).isEqualTo("reasonForTheChange");
        assertThat(TemplateTagger.camel("  ")).isEqualTo("part");
        TemplatePart carried = new TemplatePart("part-1", "d.p23", null, TemplatePartKind.NARRATIVE,
                ReportTemplateField.CUSTOM, "Why they would move", "Their reason, from the calls.",
                TemplateIfEmpty.BLANK, "Hobbies", false, List.of(), "custom.reasonForChange", true, true);
        TemplateMapping byHand = new TemplateMapping("en", List.of(), List.of(carried), List.of(), List.of(), null,
                true, false);
        assertThat(TemplateTagger.customTags(byHand, TemplateRanges.of(outline)).values())
                .containsExactly("custom.reasonForChange");
    }

    @Test
    @DisplayName("the template's further examples of a block are in no report, rows and paragraphs alike")
    void furtherExamplesAreTakenOut() {
        byte[] sampled = SampledReportTemplate.docx();
        TemplateMapping read = new TemplateMapChecks(DocxOutline.of(DocxPackage.read(sampled))).checked(
                new ModelAnswer("en", List.of(), List.of(
                        part("d.p2", null, "value", "career.employers.span", "Dates", true),
                        part("d.p3", null, "value", "career.employers.name", "Company", true),
                        part("d.p9", "xxx", "value", "education.schools.name", "University", true),
                        part("d.p10", "xxx", "value", "education.schools.detail", "Degree", true)),
                        List.of(new ModelRepeat("career.employers", "d.t1.r1", "d.t1.r3", null, true),
                                new ModelRepeat("education.schools", "d.p9", "d.p10", "d.p12", true)),
                        List.of(), null));
        TemplateFields candidate = TemplateFields.builder()
                .fields("career", TemplateFields.builder().items("employers", List.of(
                        TemplateFields.builder().text("name", "Harbourline").text("span", "2018 – Present").build(),
                        TemplateFields.builder().text("name", "Cedarway").text("span", "2012 – 2018").build()))
                        .build())
                .fields("education", TemplateFields.builder().items("schools", List.of(
                        TemplateFields.builder().text("name", "Imperial College").text("detail", "MSc Finance")
                                .build())).build())
                .build();

        List<String> text = textOf(new DocxTemplateRenderer(Clock.systemUTC())
                .render(TemplateTagger.tag(sampled, read), candidate, DocxProperties.NONE).content());

        assertThat(text).contains("Harbourline", "Cedarway", "University: Imperial College", "Degree: MSc Finance")
                .doesNotContain("Company Name", "2015 – 2018", "2010 – 2015", "University: xxx", "Degree: xxx");
        assertThat(text).filteredOn(line -> line.startsWith("University:")).hasSize(1);
    }

    @Test
    @DisplayName("a row hidden when its only value is empty draws, filled or not, when it ends on an example bullet")
    void aHiddenRowEndingOnADroppedBulletStillDraws() {
        byte[] sampled = SampledReportTemplate.docx();
        TemplatePart achievements = new TemplatePart("part-1", "d.p26", null, TemplatePartKind.NARRATIVE,
                ReportTemplateField.EVALUATION_SUMMARY, null, null, TemplateIfEmpty.HIDE, "Key Achievements", true,
                List.of("d.p27"), null, true, false);
        byte[] tagged = TemplateTagger.tag(sampled, new TemplateMapping("en", List.of(), List.of(achievements),
                List.of(), List.of(), null, false, false));
        DocxTemplateRenderer renderer = new DocxTemplateRenderer(Clock.systemUTC());

        List<String> filled = textOf(renderer.render(tagged, TemplateFields.builder()
                .fields("evaluation", TemplateFields.builder().text("summary", "Raised the bond").build()).build(),
                DocxProperties.NONE).content());
        List<String> empty = textOf(renderer.render(tagged, TemplateFields.builder().build(), DocxProperties.NONE)
                .content());

        assertThat(filled).contains("Key Achievements:", "Raised the bond").doesNotContain("Xxx;", "Xxx.");
        assertThat(empty).doesNotContain("Key Achievements:", "Xxx;", "Xxx.");
    }

    @Test
    @DisplayName("a row whose lines all go goes with them; the \"or\" between layouts goes with the one not kept")
    void nothingIsLeftOfWhatGoes() {
        byte[] sampled = SampledReportTemplate.docx();
        TemplatePart hobby = new TemplatePart("part-1", "d.p34", "xxx", TemplatePartKind.VALUE,
                ReportTemplateField.CUSTOM, "Hobby", "The candidate's hobbies, in a few words.", TemplateIfEmpty.BLANK,
                "Hobby", true, List.of("d.p35"), null, true, false);
        TemplateChoice courses = new TemplateChoice("choice-1", List.of(new TemplateChoiceOption("One line",
                "d.p31", "d.p31"), new TemplateChoiceOption("A list", "d.p33", "d.p33")), 0, true, false);

        byte[] tagged = TemplateTagger.tag(sampled, new TemplateMapping("en", List.of(), List.of(hobby), List.of(),
                List.of(courses), null, false, false));

        assertThat(textOf(tagged)).contains("Course: xxx").doesNotContain("or", "Course list: xxx");
        assertThat(DocxOutline.of(DocxPackage.read(tagged)).rows()).filteredOn(row -> row.table().equals("d.t4"))
                .hasSize(1);
    }

    @Test
    @DisplayName("a repeat's last row that the removals empty is trimmed off it, so no blank row prints per item")
    void aRepeatEndingOnRemovedLinesIsTrimmed() {
        byte[] sampled = SampledReportTemplate.docx();
        TemplatePart span = new TemplatePart("part-1", "d.p2", null, TemplatePartKind.VALUE,
                ReportTemplateField.EMPLOYER_SPAN, null, null, TemplateIfEmpty.BLANK, "Dates", false, List.of(), null,
                true, false);
        TemplatePart name = new TemplatePart("part-2", "d.p3", null, TemplatePartKind.VALUE,
                ReportTemplateField.EMPLOYER_NAME, null, null, TemplateIfEmpty.BLANK, "Company", false,
                List.of("d.p4", "d.p5"), null, true, false);
        TemplateMapping read = new TemplateMapping("en", List.of(), List.of(span, name), List.of(new TemplateRepeat(
                "repeat-1", ReportTemplateField.CAREER, "d.t1.r1", "d.t1.r2", true)), List.of(), null, false, false);
        TemplateFields candidate = TemplateFields.builder()
                .fields("career", TemplateFields.builder().items("employers", List.of(
                        TemplateFields.builder().text("name", "Harbourline").text("span", "2018 – Present").build(),
                        TemplateFields.builder().text("name", "Cedarway").text("span", "2012 – 2018").build()))
                        .build())
                .build();

        byte[] drawn = new DocxTemplateRenderer(Clock.systemUTC())
                .render(TemplateTagger.tag(sampled, read), candidate, DocxProperties.NONE).content();

        assertThat(textOf(drawn)).contains("Harbourline", "Cedarway").doesNotContain("2015 – 2018");
        assertThat(DocxOutline.of(DocxPackage.read(drawn)).rows()).filteredOn(row -> row.table().equals("d.t1"))
                .hasSize(3);
    }

    @Test
    @DisplayName("a part the admin leaves out and leftover text they remove are in no report; what they keep stays")
    void whatTheAdminLeavesOutIsGone() {
        byte[] sampled = SampledReportTemplate.docx();
        DocxOutline sampledOutline = DocxOutline.of(DocxPackage.read(sampled));
        TemplatePart consultant = new TemplatePart("part-1", "d.p14", null, TemplatePartKind.REMOVED, null, null,
                null, TemplateIfEmpty.BLANK, "Consultant", false, List.of("d.p15"), null, false, true);
        TemplateMapping leftOut = new TemplateMapping("en", List.of(), List.of(consultant), List.of(), List.of(),
                null, false, false);
        TemplateMapping decided = leftOut.withLeftovers(TemplateLeftovers.of(sampledOutline, leftOut).stream()
                .map(leftover -> leftover.decided(leftover.paragraph().equals("d.p9") ? TemplateLeftoverDecision.KEEP
                        : TemplateLeftoverDecision.REMOVE))
                .toList());

        List<String> text = textOf(new DocxTemplateRenderer(Clock.systemUTC())
                .render(TemplateTagger.tag(sampled, decided), TemplateFields.builder().build(), DocxProperties.NONE)
                .content());

        assertThat(text).contains("CAREER", "University: xxx", "Prepared for the client.")
                .doesNotContain("Jane Doe", "jane.doe@firm.example", "+44 20 7946 0000", "Company Name",
                        "Degree: xxx", "A summary of Name of Candidate for Company Name.");
    }

    private static List<String> textOf(byte[] docx) {
        return DocxOutline.of(DocxPackage.read(docx)).paragraphs().stream().map(OutlineParagraph::text).toList();
    }
}
