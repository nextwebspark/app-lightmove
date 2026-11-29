package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.CandidateSource;
import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CandidateScorecardTest {

    private static final UUID CONSULTANT = UUID.randomUUID();
    private static final EvidenceSource PROFILE =
            new EvidenceSource(EvidenceSourceKind.PROFILE, null, "LinkedIn profile", null);
    private static final EvidenceSource NOTE = new EvidenceSource(EvidenceSourceKind.NOTE, UUID.randomUUID(),
            "Note · Yara Haddad", Instant.parse("2026-09-16T09:00:00Z"));

    @Test
    @DisplayName("the AI fills what nobody scored and leaves a consultant's score and words alone")
    void theAiNeverOverwritesAConsultant() {
        CandidateScorecard scorecard = scorecard();
        scorecard.record(List.of(capitalMarkets(7, "Ran the 2019 listing.")),
                report("Their own summary.", null), false, CONSULTANT, Instant.now());

        boolean changed = scorecard.applyAiDraft(List.of(capitalMarkets(3, "AI view."), treasury(6, "Group treasury.")),
                report("AI summary.", "AI concerns."), Instant.now());

        assertThat(changed).isTrue();
        assertThat(scorecard.getScores()).containsExactly(capitalMarkets(7, "Ran the 2019 listing."),
                treasury(6, "Group treasury."));
        assertThat(scorecard.getReport().careerSummary()).isEqualTo("Their own summary.");
        assertThat(scorecard.getReport().concerns()).isEqualTo("AI concerns.");
        assertThat(scorecard.getAiDrafted()).containsExactlyInAnyOrder(treasury(0, null).matchKey(),
                CandidateScorecard.draftKeyOf(ScorecardReportSection.CONCERNS));
    }

    @Test
    @DisplayName("a re-run rewrites the AI's own untouched draft, but a value a consultant changed is theirs")
    void anEditMakesAnAiValueTheConsultants() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(capitalMarkets(5, "First read."), treasury(4, "Thin.")),
                ScorecardReport.empty(), Instant.now());
        scorecard.record(List.of(capitalMarkets(5, "First read."), treasury(6, "Confirmed by a referee.")),
                ScorecardReport.empty(), false, CONSULTANT, Instant.now());

        scorecard.applyAiDraft(List.of(capitalMarkets(8, "Second read."), treasury(2, "Second read.")),
                ScorecardReport.empty(), Instant.now());

        assertThat(scorecard.getScores()).containsExactly(capitalMarkets(8, "Second read."),
                treasury(6, "Confirmed by a referee."));
        assertThat(scorecard.getAiDrafted()).containsExactly(capitalMarkets(0, null).matchKey());
    }

    @Test
    @DisplayName("marking it reviewed adopts every AI value, so a later run changes nothing and it stays reviewed")
    void aReviewAdoptsTheDraft() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(capitalMarkets(5, "AI read.")), report("AI summary.", null), Instant.now());
        scorecard.record(List.of(capitalMarkets(5, "AI read.")), report("AI summary.", null), true, CONSULTANT,
                Instant.now());

        boolean changed = scorecard.applyAiDraft(List.of(capitalMarkets(9, "Another read.")),
                report("Another summary.", null), Instant.now());

        assertThat(changed).isFalse();
        assertThat(scorecard.getAiDrafted()).isEmpty();
        assertThat(scorecard.getStatus()).isEqualTo(ScorecardStatus.REVIEWED);
        assertThat(scorecard.getScores()).containsExactly(capitalMarkets(5, "AI read."));
    }

    @Test
    @DisplayName("a draft that fills anything makes a reviewed assessment a draft again")
    void aChangingDraftReopensAReview() {
        CandidateScorecard scorecard = scorecard();
        scorecard.record(List.of(capitalMarkets(7, null)), ScorecardReport.empty(), true, CONSULTANT, Instant.now());

        scorecard.applyAiDraft(List.of(treasury(6, "Group treasury.")), ScorecardReport.empty(), Instant.now());

        assertThat(scorecard.getStatus()).isEqualTo(ScorecardStatus.DRAFT);
        assertThat(scorecard.getReviewedAt()).isNull();
        assertThat(scorecard.getAiDraftedAt()).isNotNull();
    }

    @Test
    @DisplayName("editing an AI-drafted report section makes it the consultant's")
    void editingASectionTakesItFromTheAi() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(), report("AI summary.", "AI concerns."), Instant.now());

        scorecard.record(List.of(), report("AI summary.", "My concerns."), false, CONSULTANT, Instant.now());

        assertThat(scorecard.getAiDrafted())
                .containsExactly(CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY));
    }

    @Test
    @DisplayName("nothing is left to draft once every score and section is a consultant's")
    void nothingOpenOnceEverythingIsTheConsultants() {
        CandidateScorecard scorecard = scorecard();
        List<String> brief = List.of(capitalMarkets(0, null).matchKey(), treasury(0, null).matchKey());
        assertThat(scorecard.hasOpenAmong(brief)).isTrue();

        scorecard.record(List.of(capitalMarkets(7, null), treasury(6, null)),
                new ScorecardReport("a", "b", "c", "d", "e"), false, CONSULTANT, Instant.now());
        assertThat(scorecard.hasOpenAmong(brief)).isFalse();

        scorecard.applyAiDraft(List.of(), new ScorecardReport(null, null, null, null, null), Instant.now());
        assertThat(scorecard.hasOpenAmong(List.of(capitalMarkets(0, null).matchKey(), "BEHAVIOURAL:new one")))
                .isTrue();
    }

    @Test
    @DisplayName("an AI value saved as it was keeps its sources; one a person changed, or sent with its own, has none")
    void sourcesAreTheServersToKeep() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(capitalMarkets(7, "Led the IPO.").withSources(List.of(PROFILE)),
                treasury(5, "Thin.").withSources(List.of(PROFILE))), ScorecardReport.empty(), Instant.now());

        scorecard.record(List.of(capitalMarkets(7, "Led the IPO."), treasury(6, "Thin.")), ScorecardReport.empty(),
                false, CONSULTANT, Instant.now());

        assertThat(scorecard.getScores()).containsExactly(
                capitalMarkets(7, "Led the IPO.").withSources(List.of(PROFILE)), treasury(6, "Thin."));

        scorecard.record(List.of(capitalMarkets(7, "Led the IPO."), treasury(6, "Thin.").withSources(List.of(NOTE))),
                ScorecardReport.empty(), false, CONSULTANT, Instant.now());
        assertThat(scorecard.getScores().get(1).sources()).as("a sender never names a source").isEmpty();
    }

    @Test
    @DisplayName("an insufficient-evidence mark is never the AI's draft, stays open, and outlives a save until scored")
    void anInsufficientEvidenceMarkHoldsUntilSomebodyScores() {
        CandidateScorecard scorecard = scorecard();
        CriterionScore lacking = CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Board presence", 40);
        ScorecardReport lackingMotivation = ScorecardReport.empty()
                .withEvidence(ReportSectionEvidence.lacking(ScorecardReportSection.MOTIVATION));

        boolean changed = scorecard.applyAiDraft(List.of(lacking, capitalMarkets(7, "Led the IPO.")),
                lackingMotivation, Instant.now());

        assertThat(changed).isTrue();
        assertThat(scorecard.getAiDrafted()).containsExactly(capitalMarkets(0, null).matchKey());
        assertThat(scorecard.getScores()).contains(lacking);
        assertThat(scorecard.getReport().evidenceOf(ScorecardReportSection.MOTIVATION).insufficientEvidence())
                .isTrue();

        scorecard.record(List.of(capitalMarkets(8, "Led the IPO.")), ScorecardReport.empty(), false, CONSULTANT,
                Instant.now());
        assertThat(scorecard.getScores()).contains(lacking);
        assertThat(scorecard.getReport().evidenceOf(ScorecardReportSection.MOTIVATION).insufficientEvidence())
                .as("left blank, the section still lacks evidence").isTrue();
        assertThat(scorecard.hasOpenAmong(List.of(lacking.matchKey()))).as("a note filed since may speak to it")
                .isTrue();

        scorecard.record(List.of(capitalMarkets(8, "Led the IPO."),
                        new CriterionScore(CompetencyPanel.BEHAVIOURAL, "Board presence", 40, 4, null)),
                new ScorecardReport(null, null, null, null, "Wants a listing."), false, CONSULTANT, Instant.now());
        assertThat(scorecard.getScores()).extracting(CriterionScore::insufficientEvidence).containsOnly(false);
        assertThat(scorecard.getReport().evidence()).isEmpty();
    }

    @Test
    @DisplayName("a mark on a criterion the brief dropped, carried through a save, stays a mark")
    void aRetiredMarkStaysAMark() {
        CandidateScorecard scorecard = scorecard();
        CriterionScore lacking = CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Board presence", 40);
        scorecard.applyAiDraft(List.of(lacking, capitalMarkets(7, "Led the IPO.")), ScorecardReport.empty(),
                Instant.now());

        scorecard.record(List.of(capitalMarkets(7, "Led the IPO."), lacking), ScorecardReport.empty(), false,
                CONSULTANT, Instant.now());

        assertThat(scorecard.getScores()).contains(lacking);
    }

    @Test
    @DisplayName("a later draft writes over an insufficient-evidence mark, and a mark over the AI's own older value")
    void aMarkIsNobodysJudgement() {
        CandidateScorecard scorecard = scorecard();
        CriterionScore drafted = new CriterionScore(CompetencyPanel.BEHAVIOURAL, "Board presence", 40, 6,
                "Inferred from her career.");
        scorecard.applyAiDraft(List.of(drafted), report("Career.", null), Instant.now());

        scorecard.applyAiDraft(List.of(CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Board presence",
                40)), ScorecardReport.empty(), Instant.now());
        assertThat(scorecard.getScores()).singleElement().satisfies(score -> {
            assertThat(score.insufficientEvidence()).isTrue();
            assertThat(score.score()).isNull();
        });
        assertThat(scorecard.getAiDrafted()).doesNotContain(drafted.matchKey());

        CriterionScore fromANote = new CriterionScore(CompetencyPanel.BEHAVIOURAL, "Board presence", 40, 7,
                "A note records it.", List.of(NOTE), false);
        scorecard.applyAiDraft(List.of(fromANote), ScorecardReport.empty(), Instant.now());
        assertThat(scorecard.getScores()).containsExactly(fromANote);
        assertThat(scorecard.getAiDrafted()).contains(fromANote.matchKey());
    }

    @Test
    @DisplayName("words applied from a call make the section a person's, with no AI sources and no mark")
    void aSectionWrittenFromACallHasNoAiSources() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(), ScorecardReport.empty()
                .withEvidence(ReportSectionEvidence.lacking(ScorecardReportSection.MOTIVATION)), Instant.now());

        scorecard.writeSection(ScorecardReportSection.MOTIVATION, "From the call: wants group scope.", CONSULTANT);

        assertThat(scorecard.getReport().motivation()).isEqualTo("From the call: wants group scope.");
        assertThat(scorecard.getReport().evidence()).isEmpty();
    }

    private static CandidateScorecard scorecard() {
        Person person = Person.founded(UUID.randomUUID(), UUID.randomUUID(), CandidateSource.MANUAL, details());
        Candidate candidate = Candidate.mapped(UUID.randomUUID(), UUID.randomUUID(), null, TriageCompanyStatus.IN_UNIVERSE, person,
                CandidateSource.MANUAL, PipelineTestStatuses.identified(), details());
        return CandidateScorecard.startFor(candidate, UUID.randomUUID());
    }

    private static CandidateDetails details() {
        return new CandidateDetails("Sample Person", null, null, null, null, null, null, null, null, null, null,
                null, null, null, CandidateCompensation.unknown(), MoveExpectations.unknown(), CandidateProfile.empty(),
                null);
    }

    private static CriterionScore capitalMarkets(Integer score, String evidence) {
        return new CriterionScore(CompetencyPanel.TECHNICAL, "Capital markets", 60, score, evidence);
    }

    private static CriterionScore treasury(Integer score, String evidence) {
        return new CriterionScore(CompetencyPanel.TECHNICAL, "Treasury", 40, score, evidence);
    }

    private static ScorecardReport report(String careerSummary, String concerns) {
        return new ScorecardReport(careerSummary, null, concerns, null, null);
    }
}
