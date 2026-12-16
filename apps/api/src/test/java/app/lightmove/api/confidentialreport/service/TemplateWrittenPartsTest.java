package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.DraftEntryEdit;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftWrittenPart;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.confidentialreport.model.WrittenPlace;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A firm's written parts follow the employer and the role they were written for, whatever the panel does around them. */
class TemplateWrittenPartsTest {

    private static final List<WrittenPlace> PLACES = List.of(
            new WrittenPlace("custom.hobbies", "Hobbies", null),
            new WrittenPlace("customCompanyNote", "About the company", ReportTemplateField.CAREER),
            new WrittenPlace("customReasonForLeaving", "Reason for leaving", ReportTemplateField.ROLES));

    private static final String HARBOURLINE = "Group Finance Director · 2019 – Present\nFinance Director · 2015 – 2019";

    private final ReportDraft written = TemplateWrittenParts.written(
            TemplateWrittenParts.placed(new ReportDraft(List.of(), List.of(
                    new DraftEntry("Harbourline Holdings", HARBOURLINE, ReportSource.CV, List.of()),
                    new DraftEntry("Cedarway Group", "Controller · 2010 – 2015", ReportSource.CV, List.of())),
                    List.of(), List.of(), Set.of(), List.of()), PLACES),
            Map.of("t:custom.hobbies", answer("Sailing"),
                    "c0:customCompanyNote", answer("A Gulf holding group"),
                    "c0.r0:customReasonForLeaving", answer("Still there"),
                    "c0.r1:customReasonForLeaving", answer("Promoted to group"),
                    "c1.r0:customReasonForLeaving", answer("Moved to Dubai")));

    @Test
    @DisplayName("each part is placed once at the top, once an employer and once each of its roles")
    void eachPartHasItsPlace() {
        assertThat(written.written()).extracting(DraftWrittenPart::value).containsExactly("Sailing");
        assertThat(written.career().getFirst().written()).extracting(DraftWrittenPart::tag, DraftWrittenPart::role,
                        DraftWrittenPart::value)
                .containsExactly(
                        tuple("customCompanyNote", null, "A Gulf holding group"),
                        tuple("customReasonForLeaving", 0, "Still there"),
                        tuple("customReasonForLeaving", 1, "Promoted to group"));
        assertThat(written.places()).isEqualTo(PLACES);
    }

    @Test
    @DisplayName("an employer added above the others starts with nothing written, never its neighbour's parts")
    void aNewEntryWaitsToBeWritten() {
        ReportDraft edited = ReportDraftEdits.apply(written, career(
                new DraftEntryEdit("Northwind Partners", "Adviser · 2024 – Present"),
                new DraftEntryEdit("Harbourline Holdings", HARBOURLINE),
                new DraftEntryEdit("Cedarway Group", "Controller · 2010 – 2015")));

        assertThat(edited.career().getFirst().written()).extracting(DraftWrittenPart::role, DraftWrittenPart::value)
                .containsExactly(tuple(null, null),
                        tuple(0, null));
        assertThat(edited.career().get(1).written()).extracting(DraftWrittenPart::value)
                .containsExactly("A Gulf holding group", "Still there", "Promoted to group");
        assertThat(edited.career().get(2).written()).extracting(DraftWrittenPart::value)
                .containsExactly(null, "Moved to Dubai");
    }

    @Test
    @DisplayName("a role written in above the others leaves each part with its own role, and the new one waits")
    void aRoleKeepsItsPart() {
        ReportDraft edited = ReportDraftEdits.apply(written, career(
                new DraftEntryEdit("Harbourline Holdings", "Chief Financial Officer · 2025 – Present\n" + HARBOURLINE),
                new DraftEntryEdit("Cedarway Group", "Controller · 2010 – 2015")));

        assertThat(edited.career().getFirst().source()).isEqualTo(ReportSource.YOU);
        assertThat(edited.career().getFirst().written()).extracting(DraftWrittenPart::role, DraftWrittenPart::value)
                .containsExactly(tuple(null, "A Gulf holding group"),
                        tuple(0, null),
                        tuple(1, "Still there"),
                        tuple(2, "Promoted to group"));
    }

    @Test
    @DisplayName("a template changed since keeps the words of each part still asked for, and places the new one")
    void aChangedTemplateKeepsWhatStillFits() {
        List<WrittenPlace> changed = List.of(
                new WrittenPlace("custom.hobbies", "Interests", null),
                new WrittenPlace("custom.languagesSpoken", "Languages spoken", null));

        ReportDraft placed = TemplateWrittenParts.placed(written, changed);

        assertThat(placed.written()).extracting(DraftWrittenPart::label, DraftWrittenPart::value)
                .containsExactly(tuple("Interests", "Sailing"),
                        tuple("Languages spoken", null));
        assertThat(placed.career()).allSatisfy(entry -> assertThat(entry.written()).isEmpty());
        assertThat(placed.places()).isEqualTo(changed);
    }

    private static ConfidentialReportDraftRequest career(DraftEntryEdit... entries) {
        return new ConfidentialReportDraftRequest(0L, null, List.of(entries), null, null, null);
    }

    private static WrittenPart answer(String text) {
        return new WrittenPart(text, List.of());
    }
}
