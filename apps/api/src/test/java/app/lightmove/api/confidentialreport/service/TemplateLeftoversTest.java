package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplateLeftoverDecision;
import app.lightmove.api.confidentialreport.constant.TemplateLeftoverReason;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.model.TemplateLeftover;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The template's own example text that would reach a client unseen, found in an invented firm's template. */
class TemplateLeftoversTest {

    private final DocxOutline outline = DocxOutline.of(DocxPackage.read(SampledReportTemplate.docx()));

    @Test
    @DisplayName("a placeholder, a sample date or a contact no part fills is found, the contact never kept in its text")
    void placeholdersAndContactsAreFound() {
        List<TemplateLeftover> found = TemplateLeftovers.of(outline, mappingOf(whole("d.p14",
                ReportTemplateField.CONSULTANT_NAME)));

        assertThat(found).extracting(TemplateLeftover::paragraph).containsExactly("d.p3", "d.p5", "d.p7", "d.p9",
                "d.p10", "d.p11", "d.p12", "d.p15", "d.p16", "d.p17", "d.p22", "d.p24", "d.p26", "d.p27", "d.p30",
                "d.p31", "d.p33", "d.p34", "d.p35");
        assertThat(found).filteredOn(leftover -> leftover.reason() == TemplateLeftoverReason.CONTACT)
                .extracting(TemplateLeftover::paragraph).containsExactly("d.p15", "d.p16");
        assertThat(found).extracting(TemplateLeftover::text).noneMatch(text -> text.contains("jane.doe"))
                .noneMatch(text -> text.contains("7946"));
        assertThat(found).extracting(TemplateLeftover::decision).containsOnlyNulls();
    }

    @Test
    @DisplayName("a sentence is left over while any of its samples is, and not once each is filled")
    void aSentenceWithEverySampleFilledIsNoLeftover() {
        TemplatePart candidate = within("part-1", "Name of Candidate", ReportTemplateField.CANDIDATE_NAME);
        TemplatePart client = within("part-2", "Company Name", ReportTemplateField.POSITION_CLIENT);

        assertThat(TemplateLeftovers.of(outline, mappingOf(candidate))).extracting(TemplateLeftover::paragraph)
                .contains("d.p17");
        assertThat(TemplateLeftovers.of(outline, mappingOf(candidate, client)))
                .extracting(TemplateLeftover::paragraph).doesNotContain("d.p17");
    }

    @Test
    @DisplayName("a sample name the reading replaced in one place is left over wherever else it stands, a footer too")
    void aSampleNameLeftElsewhereIsFound() {
        TemplatePart consultant = new TemplatePart("part-1", "d.p14", "Jane Doe", TemplatePartKind.VALUE,
                ReportTemplateField.CONSULTANT_NAME, null, null, TemplateIfEmpty.BLANK, "Consultant", false, List.of(),
                null, true, false);

        assertThat(TemplateLeftovers.of(outline, mappingOf(consultant))).extracting(TemplateLeftover::paragraph)
                .contains("d.p19").doesNotContain("d.p14", "d.p18");
        assertThat(TemplateLeftovers.of(outline, mappingOf(whole("d.p14", ReportTemplateField.CONSULTANT_NAME))))
                .extracting(TemplateLeftover::paragraph).doesNotContain("d.p19");
    }

    @Test
    @DisplayName("a bullet no part fills inside a repeated block is an example printed per item; outside one it is not")
    void anUnfilledBulletInARepeatIsFound() {
        TemplatePart years = whole("d.p36", ReportTemplateField.EMPLOYER_SPAN);
        TemplateMapping repeated = new TemplateMapping("en", List.of(), List.of(years), List.of(new TemplateRepeat(
                "repeat-1", ReportTemplateField.CAREER, "d.p36", "d.p37", true)), List.of(), null, false, false);

        assertThat(TemplateLeftovers.of(outline, repeated)).extracting(TemplateLeftover::paragraph).contains("d.p37");
        assertThat(TemplateLeftovers.of(outline, mappingOf(years))).extracting(TemplateLeftover::paragraph)
                .doesNotContain("d.p37");
    }

    @Test
    @DisplayName("an admin's word stays with its paragraph when the copy is tagged again; a file tagged by hand has none")
    void aDecisionStaysWithItsParagraph() {
        TemplateMapping mapping = mappingOf(whole("d.p14", ReportTemplateField.CONSULTANT_NAME));
        TemplateMapping decided = mapping.withLeftovers(TemplateLeftovers.of(outline, mapping).stream()
                .map(leftover -> leftover.paragraph().equals("d.p16")
                        ? leftover.decided(TemplateLeftoverDecision.KEEP) : leftover)
                .toList());

        assertThat(TemplateLeftovers.of(outline, decided)).filteredOn(leftover -> leftover.decision() != null)
                .extracting(TemplateLeftover::paragraph).containsExactly("d.p16");
        assertThat(TemplateLeftovers.of(outline, new TemplateMapping("en", List.of(), List.of(), List.of(),
                List.of(), null, true, false))).isEmpty();
    }

    private static TemplateMapping mappingOf(TemplatePart... parts) {
        return new TemplateMapping("en", List.of(), List.of(parts), List.of(), List.of(), null, false, false);
    }

    private static TemplatePart whole(String paragraph, ReportTemplateField field) {
        return new TemplatePart("part-" + paragraph, paragraph, null, TemplatePartKind.VALUE, field, null, null,
                TemplateIfEmpty.BLANK, field.label(), false, List.of(), null, true, false);
    }

    private static TemplatePart within(String id, String replace, ReportTemplateField field) {
        return new TemplatePart(id, "d.p17", replace, TemplatePartKind.VALUE, field, null, null,
                TemplateIfEmpty.BLANK, field.label(), false, List.of(), null, true, false);
    }
}
