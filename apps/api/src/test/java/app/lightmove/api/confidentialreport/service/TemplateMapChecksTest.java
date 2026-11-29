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
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelAnswer;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelPart;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRating;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the checks keep of a model's reading of an invented firm's template, and what they hold back for the admin. */
class TemplateMapChecksTest {

    private final DocxOutline outline = DocxOutline.of(DocxPackage.read(FictionalReportTemplate.docx()));
    private final TemplateMapChecks checks = new TemplateMapChecks(outline);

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
        assertThat(mapping.unconfirmed()).isEqualTo(3 + 4);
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

    private static TemplatePart partAt(TemplateMapping mapping, String paragraph) {
        return mapping.parts().stream().filter(part -> part.paragraph().equals(paragraph)).findFirst().orElseThrow();
    }
}
