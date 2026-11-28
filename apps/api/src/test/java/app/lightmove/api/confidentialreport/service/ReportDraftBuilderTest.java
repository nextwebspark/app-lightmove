package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.dto.ScorecardReportDto;
import app.lightmove.api.confidentialreport.constant.DraftFieldKey;
import app.lightmove.api.confidentialreport.constant.DraftNotice;
import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.confidentialreport.constant.ReportSource;
import app.lightmove.api.confidentialreport.model.CvEmployer;
import app.lightmove.api.confidentialreport.model.CvEmployerRole;
import app.lightmove.api.confidentialreport.model.CvFacts;
import app.lightmove.api.confidentialreport.model.CvLanguage;
import app.lightmove.api.confidentialreport.model.CvRole;
import app.lightmove.api.confidentialreport.model.CvStudy;
import app.lightmove.api.confidentialreport.model.DraftEvidence;
import app.lightmove.api.confidentialreport.model.DraftField;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportNarrative;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import app.lightmove.api.notetaker.model.SuggestedValue;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Each kind of value's order of sources, the disagreements left for the researcher, and what never goes in. */
class ReportDraftBuilderTest {

    private static final CvFacts FROM_CV = new CvFacts(
            new CvRole("Group Finance Director", "Harbourline Holdings", "Group Finance Director, 2019 – Present"),
            List.of(new CvLanguage("English", "native", "English (native)"),
                    new CvLanguage("French", "professional working", "French (professional working)")),
            List.of(new CvEmployer("Harbourline Holdings", List.of(
                    new CvEmployerRole("Group Finance Director", "2019 – Present",
                            "Leads group finance across 14 operating companies and a team of 120.",
                            List.of("Refinanced USD 1.2bn of group debt at 140 basis points below the previous"
                                    + " facility."), "Group Finance Director, 2019 – Present")))),
            List.of(new CvStudy("University of Leeds", "BSc Accounting and Finance", "2004 – 2007",
                    "University of Leeds, BSc Accounting and Finance, 2004 – 2007")),
            List.of(new CvStudy("ACCA", "Fellow", "2012", "ACCA, Fellow, 2012")));

    @Test
    @DisplayName("career, languages and the current role come from the CV, each with the CV's words as evidence")
    void careerComesFromTheCvFirst() {
        ReportDraft draft = ReportDraftBuilder.build(new ReportSourcesFixture().sources(), FROM_CV,
                ReportNarrative.NONE);

        assertThat(draft.career()).singleElement().satisfies(employer -> {
            assertThat(employer.title()).isEqualTo("Harbourline Holdings");
            assertThat(employer.source()).isEqualTo(ReportSource.CV);
            assertThat(employer.text()).isEqualTo("""
                    Group Finance Director · 2019 – Present
                    Leads group finance across 14 operating companies and a team of 120.
                    - Refinanced USD 1.2bn of group debt at 140 basis points below the previous facility.""");
        });
        assertThat(field(draft, DraftFieldKey.LANGUAGES).value())
                .isEqualTo("English (native) · French (professional working)");
        assertThat(field(draft, DraftFieldKey.CURRENT_ROLE).source()).isEqualTo(ReportSource.CV);
        assertThat(field(draft, DraftFieldKey.CURRENT_ROLE).evidence())
                .containsExactly(new DraftEvidence("CV", "Group Finance Director, 2019 – Present"));
        assertThat(draft.education()).singleElement()
                .satisfies(school -> assertThat(school.text()).isEqualTo("BSc Accounting and Finance · 2004 – 2007"));
        assertThat(draft.training()).singleElement()
                .satisfies(course -> assertThat(course.text()).isEqualTo("Fellow · 2012"));
        assertThat(draft.notices()).isEmpty();
    }

    @Test
    @DisplayName("with no CV, the record's career is grouped by employer and the panel is told it can be out of date")
    void withNoCvTheRecordFillsTheCareer() {
        ReportSourcesFixture fixture = new ReportSourcesFixture();
        fixture.cv = null;

        ReportDraft draft = ReportDraftBuilder.build(fixture.sources(), CvFacts.NONE, ReportNarrative.NONE);

        assertThat(draft.career()).extracting(entry -> entry.title())
                .containsExactly("Harbourline Holdings", "Carrow & Finch");
        assertThat(draft.career().getFirst().text()).isEqualTo("""
                Group Finance Director · 2019 – Present
                Head of Financial Planning · 2015 – 2019""");
        assertThat(draft.education()).singleElement()
                .satisfies(school -> assertThat(school.text()).isEqualTo("BSc Accounting · 2004 – 2007"));
        assertThat(field(draft, DraftFieldKey.LANGUAGES).value()).isEqualTo("English · French");
        assertThat(field(draft, DraftFieldKey.CURRENT_ROLE).value())
                .isEqualTo("Group Finance Director, Harbourline Holdings");
        assertThat(draft.notices()).containsExactly(DraftNotice.NO_CV);
    }

    @Test
    @DisplayName("a call that disagrees with the record leaves both for the researcher to pick, the call's words quoted")
    void aDisagreementIsLeftToPick() {
        ReportSourcesFixture fixture = new ReportSourcesFixture()
                .saidInCall(CallSuggestionKind.NOTICE_PERIOD, SuggestedValue.text("2 months, negotiable"),
                        "It's three months on paper, but they'd let me go after two.");

        ReportDraft draft = ReportDraftBuilder.build(fixture.sources(), FROM_CV, ReportNarrative.NONE);

        DraftField notice = field(draft, DraftFieldKey.NOTICE_PERIOD);
        assertThat(notice.settled()).isFalse();
        assertThat(notice.value()).isNull();
        assertThat(notice.alternatives()).extracting(choice -> choice.value())
                .containsExactly("3 months", "2 months, negotiable");
        assertThat(notice.alternatives().get(1).from()).isEqualTo("Call · 14 Sep 2026, 12:40");
        assertThat(draft.unsettledCount()).isEqualTo(1);

        DraftField picked = notice.picked(1);
        assertThat(picked.settled()).isTrue();
        assertThat(picked.source()).isEqualTo(ReportSource.CALL);
        assertThat(picked.evidence()).containsExactly(new DraftEvidence("Call · 14 Sep 2026, 12:40",
                "It's three months on paper, but they'd let me go after two."));
    }

    @Test
    @DisplayName("a call saying what the record says is no disagreement, and fills a value the record lacks")
    void aCallAgreeingOrFillingIsNoDisagreement() {
        ReportSourcesFixture fixture = new ReportSourcesFixture()
                .saidInCall(CallSuggestionKind.LOCATION, SuggestedValue.place("dubai", "United Arab Emirates"), "Dubai")
                .saidInCall(CallSuggestionKind.NOTICE_PERIOD, SuggestedValue.text("Three months"), "three months");
        fixture.noticePeriod = null;

        ReportDraft draft = ReportDraftBuilder.build(fixture.sources(), FROM_CV, ReportNarrative.NONE);

        assertThat(field(draft, DraftFieldKey.LOCATION).source()).isEqualTo(ReportSource.RECORD);
        assertThat(field(draft, DraftFieldKey.LOCATION).value()).isEqualTo("Dubai, United Arab Emirates");
        assertThat(field(draft, DraftFieldKey.NOTICE_PERIOD).source()).isEqualTo(ReportSource.CALL);
        assertThat(field(draft, DraftFieldKey.NOTICE_PERIOD).value()).isEqualTo("Three months");
        assertThat(draft.unsettledCount()).isZero();
    }

    @Test
    @DisplayName("the contact is a personal email and a phone, never the current employer's mailbox")
    void theContactIsNeverAWorkAddress() {
        ReportSourcesFixture fixture = new ReportSourcesFixture();
        assertThat(field(ReportDraftBuilder.build(fixture.sources(), FROM_CV, ReportNarrative.NONE),
                DraftFieldKey.CONTACT).value()).isEqualTo("margot.ellery@mail.example · +971 50 123 4567");

        fixture.emails = List.of(fixture.emails.getFirst());
        assertThat(field(ReportDraftBuilder.build(fixture.sources(), FROM_CV, ReportNarrative.NONE),
                DraftFieldKey.CONTACT).value()).isEqualTo("+971 50 123 4567");
    }

    @Test
    @DisplayName("a nationality the AI proposed and nobody confirmed is left out")
    void anInferredNationalityIsLeftOut() {
        ReportSourcesFixture fixture = new ReportSourcesFixture();
        fixture.aiInferred = Set.of("nationality");

        DraftField nationality = field(ReportDraftBuilder.build(fixture.sources(), FROM_CV, ReportNarrative.NONE),
                DraftFieldKey.NATIONALITY);

        assertThat(nationality.isEmpty()).isTrue();
        assertThat(nationality.source()).isEqualTo(ReportSource.NONE);
    }

    @Test
    @DisplayName("the evaluation takes the assessment's report first, then a call's motivation, then what the AI wrote")
    void theEvaluationPrefersWhatPeopleWrote() {
        ReportSourcesFixture fixture = new ReportSourcesFixture()
                .saidInCall(CallSuggestionKind.MOTIVATION, SuggestedValue.text("Wants a group CFO seat."),
                        "A group CFO seat, with the board in the room.");
        fixture.assessed = new ScorecardReportDto("Finance leader across the Gulf.", null, "Not for the client.",
                null, null);
        ReportNarrative written = new ReportNarrative(Map.of(
                NarrativePart.SUMMARY, new WrittenPart("Never used.", List.of(new DraftEvidence("CV", "x"))),
                NarrativePart.BRINGS, new WrittenPart("Treasury depth.", List.of(new DraftEvidence("CV",
                        "Refinanced USD 1.2bn of group debt"))),
                NarrativePart.MOTIVATION, new WrittenPart("Never used either.", List.of())));

        assertThat(ReportDraftBuilder.partsToWrite(fixture.sources()))
                .containsExactlyInAnyOrder(NarrativePart.BRINGS, NarrativePart.WORKING_STYLE);
        ReportDraft draft = ReportDraftBuilder.build(fixture.sources(), FROM_CV, written);

        assertThat(field(draft, DraftFieldKey.SUMMARY).value()).isEqualTo("Finance leader across the Gulf.");
        assertThat(field(draft, DraftFieldKey.SUMMARY).source()).isEqualTo(ReportSource.ASSESSMENT);
        assertThat(field(draft, DraftFieldKey.MOTIVATION).source()).isEqualTo(ReportSource.CALL);
        assertThat(field(draft, DraftFieldKey.BRINGS).source()).isEqualTo(ReportSource.AI);
        assertThat(field(draft, DraftFieldKey.BRINGS).evidence()).isNotEmpty();
        assertThat(field(draft, DraftFieldKey.WORKING_STYLE).source()).isEqualTo(ReportSource.NONE);
        assertThat(draft.fields()).noneMatch(value -> "Not for the client.".equals(value.value()));
    }

    @Test
    @DisplayName("with AI off nothing is asked of the model, and the panel says so")
    void withAiOffNothingIsWritten() {
        ReportSourcesFixture fixture = new ReportSourcesFixture();
        fixture.aiAllowed = false;

        assertThat(ReportDraftBuilder.partsToWrite(fixture.sources())).isEqualTo(EnumSet.noneOf(NarrativePart.class));
        assertThat(ReportDraftBuilder.build(fixture.sources(), CvFacts.NONE, ReportNarrative.NONE).notices())
                .containsExactly(DraftNotice.AI_OFF);
    }

    @Test
    @DisplayName("a CV whose roles have all ended, or end at another employer, is flagged and the record's role is used")
    void anOutOfDateCvIsFlagged() {
        CvFacts ended = new CvFacts(null, List.of(), FROM_CV.employers(), List.of(), List.of());
        ReportDraft draft = ReportDraftBuilder.build(new ReportSourcesFixture().sources(), ended,
                ReportNarrative.NONE);
        assertThat(draft.notices()).contains(DraftNotice.CV_MAY_BE_OUT_OF_DATE);

        ReportSourcesFixture moved = new ReportSourcesFixture();
        moved.company = "Meridian Energy Group";
        moved.title = "Chief Financial Officer";
        ReportDraft elsewhere = ReportDraftBuilder.build(moved.sources(), FROM_CV, ReportNarrative.NONE);
        assertThat(elsewhere.notices()).contains(DraftNotice.CV_MAY_BE_OUT_OF_DATE);
        assertThat(field(elsewhere, DraftFieldKey.CURRENT_ROLE).value())
                .isEqualTo("Chief Financial Officer, Meridian Energy Group");
        assertThat(field(elsewhere, DraftFieldKey.CURRENT_ROLE).source()).isEqualTo(ReportSource.RECORD);
    }

    @Test
    @DisplayName("an assessment still in draft with something in it is called out")
    void aDraftAssessmentIsCalledOut() {
        ReportSourcesFixture fixture = new ReportSourcesFixture();
        fixture.assessmentStatus = "draft";
        fixture.scored = 2;

        assertThat(ReportDraftBuilder.build(fixture.sources(), FROM_CV, ReportNarrative.NONE).notices())
                .containsExactly(DraftNotice.ASSESSMENT_DRAFT);
    }

    private static DraftField field(ReportDraft draft, DraftFieldKey key) {
        return draft.field(key).orElseThrow();
    }
}
