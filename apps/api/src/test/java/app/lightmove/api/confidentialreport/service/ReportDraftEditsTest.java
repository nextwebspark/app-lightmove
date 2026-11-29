package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.dto.ConfidentialReportDraftRequest;
import app.lightmove.api.confidentialreport.dto.DraftEntryEdit;
import app.lightmove.api.confidentialreport.dto.DraftFieldEdit;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import app.lightmove.api.notetaker.model.SuggestedValue;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The review panel's edits over a stored draft: what keeps its source, what becomes the researcher's. */
class ReportDraftEditsTest {

    private final ReportSourcesFixture fixture = new ReportSourcesFixture()
            .saidInCall(CallSuggestionKind.NOTICE_PERIOD, SuggestedValue.text("2 months"), "two months");
    private final ReportDraft stored = ReportDraftBuilder.build(fixture.sources(), CvFacts.NONE, ReportNarrative.NONE);

    @Test
    @DisplayName("a value sent back unchanged keeps its source; a changed one is the researcher's; a pick settles")
    void editsAreAttributed() {
        ReportDraft edited = ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L, List.of(
                new DraftFieldEdit("location", "Dubai, United Arab Emirates", null),
                new DraftFieldEdit("mobility", "Open to Riyadh", null),
                new DraftFieldEdit("noticePeriod", null, 1)), null, null, null, null));

        assertThat(field(edited, DraftFieldKey.LOCATION).source()).isEqualTo(ReportSource.RECORD);
        assertThat(field(edited, DraftFieldKey.MOBILITY).source()).isEqualTo(ReportSource.YOU);
        assertThat(field(edited, DraftFieldKey.NOTICE_PERIOD).value()).isEqualTo("2 months");
        assertThat(edited.unsettledCount()).isZero();
        assertThat(edited.career()).isEqualTo(stored.career());
    }

    @Test
    @DisplayName("a disputed value left blank stays to be picked; written out, it is settled in the researcher's words")
    void aDisputeIsSettledOnlyByAChoice() {
        ConfidentialReportDraftRequest blank = new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("noticePeriod", "", null)), null, null, null, null);
        assertThat(ReportDraftEdits.apply(stored, blank).unsettledCount()).isEqualTo(1);

        ConfidentialReportDraftRequest written = new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("noticePeriod", "Ten weeks", null)), null, null, null, null);
        DraftField settled = field(ReportDraftEdits.apply(stored, written), DraftFieldKey.NOTICE_PERIOD);
        assertThat(settled.settled()).isTrue();
        assertThat(settled.source()).isEqualTo(ReportSource.YOU);
    }

    @Test
    @DisplayName("entries are replaced whole: one sent back as it was keeps its source, a new one is the researcher's")
    void entriesAreReplacedWhole() {
        ReportDraft edited = ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L, null, List.of(
                new DraftEntryEdit(stored.career().getFirst().title(), stored.career().getFirst().text()),
                new DraftEntryEdit("Northwind Partners", "Adviser · 2007"),
                new DraftEntryEdit(" ", "")), null, null, null));

        assertThat(edited.career()).extracting(entry -> entry.source())
                .containsExactly(ReportSource.RECORD, ReportSource.YOU);
    }

    @Test
    @DisplayName("the attachments sent replace the draft's, in their order and once each; none sent keeps them")
    void attachmentsAreReplacedWhole() {
        UUID cv = UUID.randomUUID();
        UUID reference = UUID.randomUUID();
        ReportDraft ticked = stored.withAttachments(List.of(cv));

        assertThat(ReportDraftEdits.apply(ticked, new ConfidentialReportDraftRequest(0L, null, null, null, null,
                Arrays.asList(reference, null, cv, reference))).attachments()).containsExactly(reference, cv);
        assertThat(ReportDraftEdits.apply(ticked, new ConfidentialReportDraftRequest(0L, null, null, null, null,
                null)).attachments()).containsExactly(cv);
        assertThat(ReportDraftEdits.apply(ticked, new ConfidentialReportDraftRequest(0L, null, null, null, null,
                List.of())).attachments()).isEmpty();
    }

    @Test
    @DisplayName("an unknown field or an alternative that is not there is refused")
    void nonsenseIsRefused() {
        assertThatThrownBy(() -> ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("salary", "lots", null)), null, null, null, null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("noticePeriod", null, 5)), null, null, null, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("a position title or a name too long to name the document is refused on its own field")
    void whatNamesTheDocumentIsHeldToItsLimits() {
        assertThatThrownBy(() -> ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("positionTitle", "C".repeat(161), null)), null, null, null, null)))
                .isInstanceOfSatisfying(ApiException.class, refused -> assertThat(refused.getFieldErrors())
                        .containsOnlyKeys("positionTitle"));
        assertThatThrownBy(() -> ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("candidateName", "M".repeat(201), null)), null, null, null, null)))
                .isInstanceOfSatisfying(ApiException.class, refused -> assertThat(refused.getFieldErrors())
                        .containsOnlyKeys("candidateName"));
        assertThat(field(ReportDraftEdits.apply(stored, new ConfidentialReportDraftRequest(0L,
                List.of(new DraftFieldEdit("summary", "S".repeat(161), null)), null, null, null, null)),
                DraftFieldKey.SUMMARY).value()).hasSize(161);
    }

    private static DraftField field(ReportDraft draft, DraftFieldKey key) {
        return draft.field(key).orElseThrow();
    }
}
