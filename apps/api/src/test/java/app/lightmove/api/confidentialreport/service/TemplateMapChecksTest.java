package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.FictionalTemplateReading.READING;
import static app.lightmove.api.confidentialreport.service.FictionalTemplateReading.onlyParts;
import static app.lightmove.api.confidentialreport.service.FictionalTemplateReading.part;
import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.RatingStyle;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelAnswer;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelPart;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRating;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRepeat;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelSection;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the checks keep of a model's reading of an invented firm's template, and what they hold back for the admin. */
class TemplateMapChecksTest {

    private final DocxOutline outline = DocxOutline.of(DocxPackage.read(FictionalReportTemplate.docx()));
    private final TemplateMapChecks checks = new TemplateMapChecks(outline);
    private final TemplateMapChecks sampled = new TemplateMapChecks(
            DocxOutline.of(DocxPackage.read(SampledReportTemplate.docx())));

    @Test
    @DisplayName("the checks keep what is in the template and fits, and flag what the reading was unsure of")
    void theChecksKeepWhatHolds() {
        TemplateMapping mapping = checks.checked(READING);

        assertThat(mapping.parts()).extracting(TemplatePart::paragraph).doesNotContain("d.p999")
                .containsOnlyOnce("d.p7");
        assertThat(mapping.repeats()).extracting(repeat -> repeat.field().value())
                .containsExactly("career.employers", "career.employers.roles");
        assertThat(mapping.rating()).isNotNull();
        assertThat(mapping.rating().bands()).extracting(Object::toString).containsExactly("2.0", "4.0", "6.0", "8.0");
        assertThat(mapping.rating().rowNames()).containsExactly("Strategic thinking", "Leadership", "Communication");
        TemplatePart age = partAt(mapping, "d.p5");
        assertThat(age.field()).isEqualTo(ReportTemplateField.CANDIDATE_AGE);
        assertThat(age.ifEmpty()).isEqualTo(TemplateIfEmpty.NOT_DISCLOSED);
        assertThat(mapping.unconfirmed()).isEqualTo(3);
        assertThat(mapping.sections()).hasSize(4);
    }

    @Test
    @DisplayName("a repeat the reading was unsure of leaves each part inside it for the admin to confirm")
    void anUnsureRepeatFlagsItsParts() {
        TemplateMapping mapping = checks.checked(FictionalTemplateReading.reading(FictionalTemplateReading.PARTS,
                false));

        assertThat(partAt(mapping, "d.p14").settled()).isFalse();
        assertThat(partAt(mapping, "d.p16").settled()).isFalse();
        assertThat(partAt(mapping, "d.p3").settled()).isTrue();
        assertThat(mapping.repeats().getFirst().settled()).isFalse();
        assertThat(mapping.unconfirmed()).isEqualTo(3 + 4 + 1);
    }

    @Test
    @DisplayName("a part asking a person's age, written as anything but its field, is held to the field")
    void aSensitiveAskIsNeverWritten() {
        TemplatePart born = checks.checked(onlyParts(new ModelPart("d.p5", null, "narrative", "custom", "Born",
                "Estimate the year of birth from the graduation year", "Born", false, null, List.of(), true)))
                .parts().getFirst();

        assertThat(born.field()).isEqualTo(ReportTemplateField.CANDIDATE_AGE);
        assertThat(born.kind()).isEqualTo(TemplatePartKind.VALUE);
        assertThat(born.instruction()).isNull();
        assertThat(born.sure()).isFalse();
    }

    @Test
    @DisplayName("the label beside a value and the instruction are read too; a word that only starts like one is not")
    void theRowAndTheInstructionAreReadForWhatIsAsked() {
        TemplateMapping mapping = checks.checked(onlyParts(
                new ModelPart("d.p5", null, "narrative", "custom", "Background", "Where they are from", "Background",
                        false, null, List.of(), true),
                new ModelPart("d.p9", null, "narrative", "custom", "Origin",
                        "Their nationality, from the passport they hold", "Origin", false, null, List.of(), true),
                new ModelPart("d.p22", null, "narrative", "custom", "Agency experience",
                        "Their agency and healthcare work", "Agency experience", false, null, List.of(), true),
                new ModelPart("d.p23", "xxx", "narrative", "custom", "Faith", "Their religion", "Religion", false,
                        null, List.of(), true)));

        assertThat(partAt(mapping, "d.p5").field()).as("the row says Born")
                .isEqualTo(ReportTemplateField.CANDIDATE_AGE);
        assertThat(partAt(mapping, "d.p9").field()).isEqualTo(ReportTemplateField.CANDIDATE_NATIONALITY);
        assertThat(partAt(mapping, "d.p22").field()).isEqualTo(ReportTemplateField.CUSTOM);
        assertThat(partAt(mapping, "d.p23").kind()).isEqualTo(TemplatePartKind.UNSUPPORTED);
        assertThat(partAt(mapping, "d.p23").settled()).isFalse();
        assertThat(TemplateMapChecks.sensitiveAsked("Date of birth / nationality"))
                .contains(ReportTemplateField.CANDIDATE_AGE);
        assertThat(TemplateMapChecks.sensitiveAsked("Agenda for the agency")).isEmpty();
    }

    @Test
    @DisplayName("a second replace of words the first already took is dropped, never left to fail the tagging")
    void overlappingReplacesKeepTheFirst() {
        TemplateMapping mapping = checks.checked(onlyParts(
                part("d.p23", "xxx", "value", "candidate.languages", "Hobbies", true),
                part("d.p23", "xx", "value", "candidate.mobility", "Hobbies", true)));

        assertThat(mapping.parts()).extracting(TemplatePart::replace).containsExactly("xxx");
    }

    @Test
    @DisplayName("a narrative filled from a list is a list; a picture part with no picture to replace is not one")
    void theKindFollowsWhatTheTemplateCanDraw() {
        TemplateMapping mapping = checks.checked(onlyParts(
                part("d.p22", null, "narrative", "evaluation.brings", "Motivation", true),
                part("d.p3", null, "image", "firm.logo", "Name", true)));

        assertThat(partAt(mapping, "d.p22").kind()).isEqualTo(TemplatePartKind.LIST);
        assertThat(partAt(mapping, "d.p3").kind()).isEqualTo(TemplatePartKind.UNSUPPORTED);
        assertThat(partAt(mapping, "d.p3").settled()).isFalse();
    }

    @Test
    @DisplayName("a bar with no picture of its own to resize is written as its level's name, for the admin to check")
    void aBarWithoutAPictureIsAWord() {
        ModelAnswer barred = new ModelAnswer("en", List.of(), READING.parts(), List.of(), List.of(),
                new ModelRating("d.t3.r2", "d.t3.r4", 1, List.of(2), "bar", null, List.of("Low", "", "", "", "High"),
                        true, true));

        TemplateMapping mapping = checks.checked(barred);

        assertThat(mapping.rating().style()).isEqualTo(RatingStyle.WORD);
        assertThat(mapping.rating().sure()).isFalse();
    }

    @Test
    @DisplayName("rows after the one an item fills, shaped like it, are the template's further examples, for the admin")
    void aRepeatOverSeveralExamplesIsCutToOne() {
        TemplateRepeat career = sampled.checked(sampledReading(
                List.of(new ModelRepeat("career.employers", "d.t1.r1", "d.t1.r3", null, true)),
                part("d.p2", null, "value", "career.employers.span", "Dates", true),
                part("d.p3", null, "value", "career.employers.name", "Company", true))).repeats().getFirst();

        assertThat(career.to()).isEqualTo("d.t1.r1");
        assertThat(career.examplesFrom()).isEqualTo("d.t1.r2");
        assertThat(career.examplesTo()).isEqualTo("d.t1.r3");
        assertThat(career.removesExamples()).isTrue();
        assertThat(career.settled()).isFalse();
    }

    @Test
    @DisplayName("examples the reading names right after a block are kept; out of place or filled, they are not")
    void theReadingsExamplesAreHeldToTheTemplate() {
        ModelPart school = part("d.p9", "xxx", "value", "education.schools.name", "University", true);
        ModelPart degree = part("d.p10", "xxx", "value", "education.schools.detail", "Degree", true);
        TemplateRepeat named = sampled.checked(sampledReading(
                List.of(new ModelRepeat("education.schools", "d.p9", "d.p10", "d.p12", true)), school, degree))
                .repeats().getFirst();
        TemplateRepeat elsewhere = sampled.checked(sampledReading(
                List.of(new ModelRepeat("education.schools", "d.p9", "d.p10", "d.t1.r3", true)), school, degree))
                .repeats().getFirst();
        TemplateRepeat filled = sampled.checked(sampledReading(
                List.of(new ModelRepeat("career.employers", "d.t1.r1", "d.t1.r1", "d.t1.r3", true)),
                part("d.p3", null, "value", "career.employers.name", "Company", true),
                part("d.p5", null, "value", "candidate.currentEmployer", "Company", true))).repeats().getFirst();

        assertThat(named.examplesFrom()).isEqualTo("d.p11");
        assertThat(named.examplesTo()).isEqualTo("d.p12");
        assertThat(named.settled()).isTrue();
        assertThat(elsewhere.hasExamples()).isFalse();
        assertThat(elsewhere.settled()).isFalse();
        assertThat(filled.hasExamples()).isFalse();
        assertThat(filled.settled()).isFalse();
    }

    @Test
    @DisplayName("the values a repeat lists among its own parts fill it; examples named by a paragraph take its row")
    void aRepeatsOwnPartsFillIt() {
        ModelRepeat career = new ModelRepeat("career.employers", "d.t1.r1", "d.t1.r1", "d.p7", true,
                List.of(part("d.p3", "Company Name", "value", "career.employers.name", "Company", true),
                        part("d.p2", null, "value", "career.employers.span", "Dates", true)));

        TemplateMapping mapping = sampled.checked(sampledReading(List.of(career),
                part("d.p14", null, "value", "consultant.name", "Consultant", true)));

        assertThat(mapping.parts()).extracting(TemplatePart::paragraph).containsExactly("d.p2", "d.p3", "d.p14");
        assertThat(partAt(mapping, "d.p3").field()).isEqualTo(ReportTemplateField.EMPLOYER_NAME);
        TemplateRepeat read = mapping.repeats().getFirst();
        assertThat(read.examplesTo()).isEqualTo("d.t1.r3");
        assertThat(read.removesExamples()).isTrue();
        assertThat(read.settled()).isTrue();
    }

    @Test
    @DisplayName("a repeat named by paragraphs across a table's cells is its rows; a heading row at its start is not")
    void aRepeatIsHeldToWholeRows() {
        TemplateRepeat career = sampled.checked(sampledReading(
                List.of(new ModelRepeat("career.employers", "d.p2", "d.p3", "d.p7", true,
                        List.of(part("d.p3", "Company Name", "value", "career.employers.name", "Company", true))))))
                .repeats().getFirst();
        TemplateRepeat schools = sampled.checked(sampledReading(
                List.of(new ModelRepeat("education.schools", "d.t2.r1", "d.t2.r2", "d.t2.r3", true,
                        List.of(part("d.p21", null, "value", "education.schools.when", "Year", true),
                                part("d.p22", "School Name", "value", "education.schools.name", "School", true))))))
                .repeats().getFirst();

        assertThat(career.from()).isEqualTo("d.t1.r1");
        assertThat(career.to()).isEqualTo("d.t1.r1");
        assertThat(career.examplesTo()).isEqualTo("d.t1.r3");
        assertThat(career.settled()).isTrue();
        assertThat(schools.from()).isEqualTo("d.t2.r2");
        assertThat(schools.to()).isEqualTo("d.t2.r2");
        assertThat(schools.examplesTo()).isEqualTo("d.t2.r3");
        assertThat(schools.settled()).as("cut by the checks, for the admin").isFalse();
    }

    @Test
    @DisplayName("a list filled from a one-line field is a value, and a list written to an instruction is prose")
    void aListOfOneLineIsAValue() {
        TemplateMapping mapping = checks.checked(onlyParts(
                new ModelPart("d.p23", "xxx", "list", "candidate.languages", null, null, "Languages", true, null,
                        List.of(), true),
                new ModelPart("d.p22", null, "list", "custom", "Hobbies", "The candidate's hobbies, in a few words.",
                        "Hobbies", true, null, List.of(), true)));

        assertThat(partAt(mapping, "d.p23").kind()).isEqualTo(TemplatePartKind.VALUE);
        assertThat(partAt(mapping, "d.p23").field()).isEqualTo(ReportTemplateField.CANDIDATE_LANGUAGES);
        assertThat(partAt(mapping, "d.p22").kind()).isEqualTo(TemplatePartKind.NARRATIVE);
        assertThat(partAt(mapping, "d.p22").field()).isEqualTo(ReportTemplateField.CUSTOM);
    }

    @Test
    @DisplayName("a repeat nothing inside fills waits for the admin, and counts toward what Publish waits on")
    void anEmptyRepeatIsFlagged() {
        TemplateMapping mapping = sampled.checked(sampledReading(
                List.of(new ModelRepeat("education.schools", "d.p9", "d.p10", null, true)),
                part("d.p14", null, "value", "consultant.name", "Consultant", true)));

        assertThat(mapping.repeats().getFirst().settled()).isFalse();
        assertThat(mapping.unconfirmed()).isEqualTo(1);
    }

    @Test
    @DisplayName("a role's field in an employer block with no roles is the employer's; any other misplaced field none")
    void aFieldOutsideItsRepeatIsNeverKept() {
        TemplateMapping mapping = sampled.checked(sampledReading(
                List.of(new ModelRepeat("career.employers", "d.t1.r1", "d.t1.r1", null, true)),
                part("d.p2", null, "value", "career.employers.roles.dates", "Dates", true),
                part("d.p3", null, "value", "career.employers.roles.title", "Title", true),
                part("d.p14", null, "value", "career.employers.name", "Consultant", true)));

        assertThat(partAt(mapping, "d.p2").field()).isEqualTo(ReportTemplateField.EMPLOYER_SPAN);
        assertThat(partAt(mapping, "d.p3").field()).isEqualTo(ReportTemplateField.EMPLOYER_TITLE);
        assertThat(partAt(mapping, "d.p3").settled()).isFalse();
        assertThat(partAt(mapping, "d.p14").kind()).isEqualTo(TemplatePartKind.UNSUPPORTED);
        assertThat(partAt(mapping, "d.p14").field()).isNull();
        assertThat(partAt(mapping, "d.p14").settled()).isFalse();
    }

    @Test
    @DisplayName("prose the reading put over a section's heading goes on the empty line under it, else waits")
    void proseOverAHeadingGoesUnderIt() {
        TemplateMapping under = sampled.checked(new ModelAnswer("en", List.of(new ModelSection("ASSESSMENT", "d.p28")),
                List.of(new ModelPart("d.p28", null, "narrative", "evaluation.summary", null, null, "Assessment", true,
                        "blank", List.of(), true)), List.of(), List.of(), null));
        TemplateMapping crowded = sampled.checked(new ModelAnswer("en", List.of(new ModelSection("CONTACT", "d.p13")),
                List.of(new ModelPart("d.p13", null, "narrative", "evaluation.summary", null, null, "Contact", true,
                        "blank", List.of(), true)), List.of(), List.of(), null));

        assertThat(under.parts().getFirst().paragraph()).isEqualTo("d.p29");
        assertThat(under.parts().getFirst().settled()).isTrue();
        assertThat(crowded.parts().getFirst().paragraph()).isEqualTo("d.p13");
        assertThat(crowded.parts().getFirst().settled()).isFalse();
    }

    @Test
    @DisplayName("a part the reading could not place always waits for the admin, however sure the reading was")
    void anUnsupportedPartIsNeverSure() {
        TemplateMapping mapping = sampled.checked(onlyParts(
                part("d.p14", null, "unsupported", null, "Consultant", true)));

        assertThat(partAt(mapping, "d.p14").settled()).isFalse();
    }

    @Test
    @DisplayName("a rating whose levels have no names waits for the admin to name them")
    void aRatingWithNamelessLevelsIsFlagged() {
        ModelAnswer nameless = new ModelAnswer("en", List.of(), READING.parts(), List.of(), List.of(),
                new ModelRating("d.t3.r2", "d.t3.r4", 1, List.of(2, 3, 4, 5, 6), "columnMark", "X",
                        List.of("", "", "", "", ""), true, true));

        assertThat(checks.checked(nameless).rating().sure()).isFalse();
    }

    private static ModelAnswer sampledReading(List<ModelRepeat> repeats, ModelPart... parts) {
        return new ModelAnswer("en", List.of(), List.of(parts), repeats, List.of(), null);
    }

    private static TemplatePart partAt(TemplateMapping mapping, String paragraph) {
        return mapping.parts().stream().filter(part -> part.paragraph().equals(paragraph)).findFirst().orElseThrow();
    }
}
