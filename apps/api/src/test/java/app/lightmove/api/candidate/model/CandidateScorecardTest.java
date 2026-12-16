package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import app.lightmove.api.candidate.constant.CandidateSource;
import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.constant.ScorecardStatus;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.llm.model.PromptVersionRef;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CandidateScorecardTest {

    private static final UUID CONSULTANT = UUID.randomUUID();
    private static final PromptVersionRef VERSION_3 = new PromptVersionRef("candidate-scorecard-draft", 3);
    private static final EvidenceSource PROFILE = new EvidenceSource(EvidenceSourceKind.PROFILE, null, null);
    private static final EvidenceSource NOTE = new EvidenceSource(EvidenceSourceKind.NOTE, UUID.randomUUID(),
            Instant.parse("2026-09-16T09:00:00Z"));

    @Test
    @DisplayName("the AI fills what nobody scored and leaves a consultant's score and words alone")
    void theAiNeverOverwritesAConsultant() {
        CandidateScorecard scorecard = scorecard();
        scorecard.record(List.of(capitalMarkets(7, "Ran the 2019 listing.")),
                report("Their own summary.", null), false, CONSULTANT, Instant.now());

        boolean changed = draft(scorecard, List.of(capitalMarkets(3, "AI view."), treasury(6, "Group treasury.")),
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
        draft(scorecard, List.of(capitalMarkets(5, "First read."), treasury(4, "Thin.")),
                ScorecardReport.empty(), Instant.now());
        scorecard.record(List.of(capitalMarkets(5, "First read."), treasury(6, "Confirmed by a referee.")),
                ScorecardReport.empty(), false, CONSULTANT, Instant.now());

        draft(scorecard, List.of(capitalMarkets(8, "Second read."), treasury(2, "Second read.")),
                ScorecardReport.empty(), Instant.now());

        assertThat(scorecard.getScores()).containsExactly(capitalMarkets(8, "Second read."),
                treasury(6, "Confirmed by a referee."));
        assertThat(scorecard.getAiDrafted()).containsExactly(capitalMarkets(0, null).matchKey());
    }

    @Test
    @DisplayName("marking it reviewed is refused while any AI draft is unconfirmed, and adopts nothing")
    void aReviewWaitsForEveryDraftToBeConfirmed() {
        CandidateScorecard scorecard = scorecard();
        draft(scorecard, List.of(capitalMarkets(5, "AI read.")), report("AI summary.", null), Instant.now());

        assertThatThrownBy(() -> scorecard.record(List.of(capitalMarkets(5, "AI read.")),
                report("AI summary.", null), true, CONSULTANT, Instant.now()))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.ASSESSMENT_UNCONFIRMED_SCORES);
        assertThat(scorecard.getAiDrafted()).containsExactlyInAnyOrder(capitalMarkets(0, null).matchKey(),
                CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY));
        assertThat(scorecard.getStatus()).isEqualTo(ScorecardStatus.DRAFT);
    }

    @Test
    @DisplayName("Confirm adopts one AI value as it stands, with its sources and the version that drafted it")
    void confirmKeepsOneDraft() {
        CandidateScorecard scorecard = scorecard();
        Instant draftedAt = Instant.parse("2026-10-13T09:00:00Z");
        scorecard.applyAiDraft(List.of(capitalMarkets(6, "Led the IPO.").withSources(List.of(PROFILE))),
                report("AI summary.", null), VERSION_3, draftedAt);

        AiDraftDecision kept = scorecard.confirm(capitalMarkets(0, null).matchKey(), CONSULTANT);

        assertThat(kept.outcome()).isEqualTo(AiDraftOutcome.KEPT);
        assertThat(kept.aiScore()).isEqualTo(6);
        assertThat(kept.finalScore()).isEqualTo(6);
        assertThat(kept.aiText()).isEqualTo("Led the IPO.");
        assertThat(kept.aiSources()).containsExactly(PROFILE);
        assertThat(kept.origin()).isEqualTo(new AiDraftOrigin("candidate-scorecard-draft", 3, draftedAt));
        assertThat(kept.origin().answeredBy()).isEqualTo(VERSION_3);
        assertThat(scorecard.getAiDrafted())
                .containsExactly(CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY));
        assertThat(scorecard.getAiDraftOrigins()).containsOnlyKeys(
                CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY));
        assertThat(scorecard.getScores()).singleElement().satisfies(score ->
                assertThat(score.sources()).as("a confirmed value keeps what it rests on").containsExactly(PROFILE));

        AiDraftDecision section = scorecard.confirm(CandidateScorecard.draftKeyOf(
                ScorecardReportSection.CAREER_SUMMARY), CONSULTANT);
        assertThat(section.finalText()).isEqualTo("AI summary.");
        assertThat(scorecard.getAiDrafted()).isEmpty();

        assertThatThrownBy(() -> scorecard.confirm(capitalMarkets(0, null).matchKey(), CONSULTANT))
                .extracting("code").isEqualTo(ErrorCode.ASSESSMENT_DRAFT_ALREADY_DECIDED);
        assertThatThrownBy(() -> scorecard.confirm("TECHNICAL:never drafted", CONSULTANT))
                .extracting("code").isEqualTo(ErrorCode.ASSESSMENT_DRAFT_ALREADY_DECIDED);

        scorecard.record(List.of(capitalMarkets(6, "Led the IPO.")), report("AI summary.", null), true, CONSULTANT,
                Instant.now());
        assertThat(scorecard.getStatus()).isEqualTo(ScorecardStatus.REVIEWED);
    }

    @Test
    @DisplayName("a save that edits an AI draft answers CHANGED, one that empties it CLEARED, and the rest stay drafts")
    void aSaveDecidesWhatItTouches() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(capitalMarkets(6, "AI read."), treasury(5, "Thin.")),
                new ScorecardReport("AI summary.", null, "AI concerns.", null, null), VERSION_3, Instant.now());

        List<AiDraftDecision> decided = scorecard.record(List.of(capitalMarkets(7, "AI read.")),
                new ScorecardReport("AI summary.", null, null, null, null), false, CONSULTANT, Instant.now());

        assertThat(decided).extracting(AiDraftDecision::key, AiDraftDecision::outcome, AiDraftDecision::aiScore,
                        AiDraftDecision::finalScore)
                .containsExactlyInAnyOrder(
                        tuple(capitalMarkets(0, null).matchKey(), AiDraftOutcome.CHANGED, 6, 7),
                        tuple(treasury(0, null).matchKey(), AiDraftOutcome.CLEARED, 5, null),
                        tuple(CandidateScorecard.draftKeyOf(ScorecardReportSection.CONCERNS), AiDraftOutcome.CLEARED,
                                null, null));
        assertThat(decided).filteredOn(decision -> decision.outcome() == AiDraftOutcome.CLEARED)
                .extracting(AiDraftDecision::aiText).containsExactlyInAnyOrder("Thin.", "AI concerns.");
        assertThat(decided).allSatisfy(decision -> assertThat(decision.origin().answeredBy()).isEqualTo(VERSION_3));
        assertThat(scorecard.getAiDrafted())
                .containsExactly(CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY));

        assertThat(scorecard.record(List.of(capitalMarkets(7, "AI read.")),
                new ScorecardReport("AI summary.", null, null, null, null), false, CONSULTANT, Instant.now()))
                .as("a value already decided is decided once").isEmpty();
    }

    @Test
    @DisplayName("a re-draft rewrites only what is still the AI's: a confirmed or changed value is the team's")
    void aRedraftNeverTouchesADecision() {
        CandidateScorecard scorecard = scorecard();
        draft(scorecard, List.of(capitalMarkets(6, "First read."), treasury(5, "First read.")),
                report("First summary.", "First concerns."), Instant.now());
        scorecard.confirm(capitalMarkets(0, null).matchKey(), CONSULTANT);
        scorecard.record(List.of(capitalMarkets(6, "First read."), treasury(8, "My read.")),
                report("First summary.", "First concerns."), false, CONSULTANT, Instant.now());
        scorecard.confirm(CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY), CONSULTANT);

        draft(scorecard, List.of(capitalMarkets(9, "Second read."), treasury(2, "Second read.")),
                report("Second summary.", "Second concerns."), Instant.now());

        assertThat(scorecard.getScores()).containsExactly(capitalMarkets(6, "First read."), treasury(8, "My read."));
        assertThat(scorecard.getReport().careerSummary()).isEqualTo("First summary.");
        assertThat(scorecard.getReport().concerns()).isEqualTo("Second concerns.");
        assertThat(scorecard.getAiDrafted())
                .containsExactly(CandidateScorecard.draftKeyOf(ScorecardReportSection.CONCERNS));
    }

    @Test
    @DisplayName("a criterion or section a person cleared stays out of every later draft, and is not open for the AI")
    void aClearedDraftIsNeverDraftedAgain() {
        CandidateScorecard scorecard = scorecard();
        List<String> brief = List.of(capitalMarkets(0, null).matchKey(), treasury(0, null).matchKey());
        draft(scorecard, List.of(capitalMarkets(6, "First read."), treasury(5, "Thin.")),
                new ScorecardReport("AI summary.", "AI value.", "AI concerns.", "AI style.", "AI motivation."),
                Instant.now());
        scorecard.record(List.of(capitalMarkets(6, "First read.")),
                new ScorecardReport("AI summary.", "AI value.", null, "AI style.", "AI motivation."), false,
                CONSULTANT, Instant.now());
        scorecard.confirm(capitalMarkets(0, null).matchKey(), CONSULTANT);
        for (ScorecardReportSection section : List.of(ScorecardReportSection.CAREER_SUMMARY,
                ScorecardReportSection.CORE_VALUE, ScorecardReportSection.WORKING_STYLE,
                ScorecardReportSection.MOTIVATION)) {
            scorecard.confirm(CandidateScorecard.draftKeyOf(section), CONSULTANT);
        }
        assertThat(scorecard.hasOpenAmong(brief)).as("a cleared key is the person's decision, not a gap").isFalse();

        boolean changed = draft(scorecard, List.of(capitalMarkets(9, "Second read."), treasury(8, "Second read.")),
                new ScorecardReport("Second summary.", null, "Second concerns.", null, null), Instant.now());

        assertThat(changed).isFalse();
        assertThat(scorecard.getScores()).containsExactly(capitalMarkets(6, "First read."));
        assertThat(scorecard.getReport().concerns()).isNull();
        assertThat(scorecard.getAiDrafted()).isEmpty();

        draft(scorecard, List.of(CriterionScore.lackingEvidence(CompetencyPanel.TECHNICAL, "Treasury", 40)),
                ScorecardReport.empty(), Instant.now());
        assertThat(scorecard.getScores()).as("not even an insufficient-evidence mark").hasSize(1);

        scorecard.record(List.of(capitalMarkets(6, "First read."), treasury(7, "My read.")),
                new ScorecardReport("AI summary.", "AI value.", "My concerns.", "AI style.", "AI motivation."), false,
                CONSULTANT, Instant.now());
        assertThat(scorecard.getScores()).as("a person still scores it by hand")
                .containsExactly(capitalMarkets(6, "First read."), treasury(7, "My read."));
        assertThat(scorecard.getReport().concerns()).isEqualTo("My concerns.");
    }

    @Test
    @DisplayName("a person scoring a criterion the AI found too little evidence for is SCORED, with no AI value")
    void scoringAnInsufficientEvidenceMarkIsScored() {
        CandidateScorecard scorecard = scorecard();
        CriterionScore lacking = CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Board presence", 40);
        draft(scorecard, List.of(lacking, capitalMarkets(7, "Led the IPO.")), ScorecardReport.empty(), Instant.now());

        List<AiDraftDecision> decided = scorecard.record(List.of(capitalMarkets(7, "Led the IPO."),
                        new CriterionScore(CompetencyPanel.BEHAVIOURAL, "Board presence", 40, 4, "Seen in a call.")),
                ScorecardReport.empty(), false, CONSULTANT, Instant.now());

        assertThat(decided).singleElement().satisfies(decision -> {
            assertThat(decision.key()).isEqualTo(lacking.matchKey());
            assertThat(decision.outcome()).isEqualTo(AiDraftOutcome.SCORED);
            assertThat(decision.aiScore()).isNull();
            assertThat(decision.finalScore()).isEqualTo(4);
            assertThat(decision.origin()).isNull();
        });
    }

    @Test
    @DisplayName("a draft that fills anything makes a reviewed assessment a draft again")
    void aChangingDraftReopensAReview() {
        CandidateScorecard scorecard = scorecard();
        scorecard.record(List.of(capitalMarkets(7, null)), ScorecardReport.empty(), true, CONSULTANT, Instant.now());

        draft(scorecard, List.of(treasury(6, "Group treasury.")), ScorecardReport.empty(), Instant.now());

        assertThat(scorecard.getStatus()).isEqualTo(ScorecardStatus.DRAFT);
        assertThat(scorecard.getReviewedAt()).isNull();
        assertThat(scorecard.getAiDraftedAt()).isNotNull();
    }

    @Test
    @DisplayName("editing an AI-drafted report section makes it the consultant's")
    void editingASectionTakesItFromTheAi() {
        CandidateScorecard scorecard = scorecard();
        draft(scorecard, List.of(), report("AI summary.", "AI concerns."), Instant.now());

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

        draft(scorecard, List.of(), new ScorecardReport(null, null, null, null, null), Instant.now());
        assertThat(scorecard.hasOpenAmong(List.of(capitalMarkets(0, null).matchKey(), "BEHAVIOURAL:new one")))
                .isTrue();
    }

    @Test
    @DisplayName("an AI value saved as it was keeps its sources; one a person changed, or sent with its own, has none")
    void sourcesAreTheServersToKeep() {
        CandidateScorecard scorecard = scorecard();
        draft(scorecard, List.of(capitalMarkets(7, "Led the IPO.").withSources(List.of(PROFILE)),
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

        boolean changed = draft(scorecard, List.of(lacking, capitalMarkets(7, "Led the IPO.")),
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
        draft(scorecard, List.of(lacking, capitalMarkets(7, "Led the IPO.")), ScorecardReport.empty(),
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
        draft(scorecard, List.of(drafted), report("Career.", null), Instant.now());

        draft(scorecard, List.of(CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Board presence",
                40)), ScorecardReport.empty(), Instant.now());
        assertThat(scorecard.getScores()).singleElement().satisfies(score -> {
            assertThat(score.insufficientEvidence()).isTrue();
            assertThat(score.score()).isNull();
        });
        assertThat(scorecard.getAiDrafted()).doesNotContain(drafted.matchKey());

        CriterionScore fromANote = new CriterionScore(CompetencyPanel.BEHAVIOURAL, "Board presence", 40, 7,
                "A note records it.", List.of(NOTE), false);
        draft(scorecard, List.of(fromANote), ScorecardReport.empty(), Instant.now());
        assertThat(scorecard.getScores()).containsExactly(fromANote);
        assertThat(scorecard.getAiDrafted()).contains(fromANote.matchKey());
    }

    @Test
    @DisplayName("words applied from a call make the section a person's, with no AI sources and no mark")
    void aSectionWrittenFromACallHasNoAiSources() {
        CandidateScorecard scorecard = scorecard();
        draft(scorecard, List.of(), ScorecardReport.empty()
                .withEvidence(ReportSectionEvidence.lacking(ScorecardReportSection.MOTIVATION)), Instant.now());

        scorecard.writeSection(ScorecardReportSection.MOTIVATION, "From the call: wants group scope.", CONSULTANT);

        assertThat(scorecard.getReport().motivation()).isEqualTo("From the call: wants group scope.");
        assertThat(scorecard.getReport().evidence()).isEmpty();
    }

    @Test
    @DisplayName("words applied from a call over the AI's own Motivation draft answer it as CHANGED")
    void aCallOverAnAiDraftChangesIt() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(), new ScorecardReport(null, null, null, null, "AI motivation.")
                .withEvidence(new ReportSectionEvidence(ScorecardReportSection.MOTIVATION, List.of(NOTE), false)),
                VERSION_3, Instant.now());

        AiDraftDecision decided = scorecard.writeSection(ScorecardReportSection.MOTIVATION,
                "AI motivation. From the call: wants group scope.", CONSULTANT).orElseThrow();

        assertThat(decided.outcome()).isEqualTo(AiDraftOutcome.CHANGED);
        assertThat(decided.aiText()).isEqualTo("AI motivation.");
        assertThat(decided.aiSources()).containsExactly(NOTE);
        assertThat(scorecard.getAiDrafted()).isEmpty();
        assertThat(scorecard.writeSection(ScorecardReportSection.MOTIVATION, "Mine.", CONSULTANT)).isEmpty();
    }

    @Test
    @DisplayName("one save keeps the drafts it names as they stand, decides the ones it changed, and may submit")
    void aSaveKeepsTheDraftsItNames() {
        CandidateScorecard scorecard = scorecard();
        scorecard.applyAiDraft(List.of(capitalMarkets(6, "Led the IPO.").withSources(List.of(PROFILE)),
                treasury(5, "Thin.")), report("AI summary.", null), VERSION_3, Instant.now());
        String careerSummary = CandidateScorecard.draftKeyOf(ScorecardReportSection.CAREER_SUMMARY);

        List<AiDraftDecision> decided = scorecard.record(List.of(capitalMarkets(6, "Led the IPO."), treasury(7, "Thin.")),
                report("AI summary.", null), List.of(capitalMarkets(0, null).matchKey(), careerSummary), true,
                CONSULTANT, Instant.now());

        assertThat(decided).extracting(AiDraftDecision::key, AiDraftDecision::outcome)
                .containsExactlyInAnyOrder(
                        tuple(capitalMarkets(0, null).matchKey(), AiDraftOutcome.KEPT),
                        tuple(treasury(0, null).matchKey(), AiDraftOutcome.CHANGED),
                        tuple(careerSummary, AiDraftOutcome.KEPT));
        assertThat(scorecard.getAiDrafted()).isEmpty();
        assertThat(scorecard.getStatus()).isEqualTo(ScorecardStatus.REVIEWED);
        assertThat(scorecard.getScores()).filteredOn(score -> score.name().equals("Capital markets")).singleElement()
                .satisfies(score -> assertThat(score.sources()).as("a kept value keeps what it rests on")
                        .containsExactly(PROFILE));
    }

    @Test
    @DisplayName("keeping a value sent changed decides it as changed, and keeping one that holds no draft is refused")
    void aKeepIsOnlyOfAnUntouchedDraft() {
        CandidateScorecard scorecard = scorecard();
        draft(scorecard, List.of(capitalMarkets(6, "Led the IPO.")), ScorecardReport.empty(), Instant.now());
        List<String> keepCapitalMarkets = List.of(capitalMarkets(0, null).matchKey());

        List<AiDraftDecision> decided = scorecard.record(List.of(capitalMarkets(4, "Led the IPO.")),
                ScorecardReport.empty(), keepCapitalMarkets, false, CONSULTANT, Instant.now());

        assertThat(decided).singleElement().extracting(AiDraftDecision::outcome).isEqualTo(AiDraftOutcome.CHANGED);
        assertThatThrownBy(() -> scorecard.record(List.of(capitalMarkets(4, "Led the IPO.")), ScorecardReport.empty(),
                keepCapitalMarkets, false, CONSULTANT, Instant.now()))
                .extracting("code").isEqualTo(ErrorCode.ASSESSMENT_DRAFT_ALREADY_DECIDED);
    }

    @Test
    @DisplayName("a save holds already only when it leaves every judgement and section as they are")
    void aResubmitChangingNothingHoldsAlready() {
        CandidateScorecard scorecard = scorecard();
        scorecard.record(List.of(capitalMarkets(7, "Led the IPO.")), report("Summary.", null), true, CONSULTANT,
                Instant.now());

        assertThat(scorecard.holdsAlready(List.of(capitalMarkets(7, "Led the IPO."), treasury(null, null)),
                report("Summary.", null))).isTrue();
        assertThat(scorecard.holdsAlready(List.of(capitalMarkets(8, "Led the IPO.")), report("Summary.", null)))
                .isFalse();
        assertThat(scorecard.holdsAlready(List.of(capitalMarkets(7, "Led the IPO.")), report("Summary.", "New.")))
                .isFalse();
        assertThat(scorecard.holdsAlready(List.of(), report("Summary.", null))).isFalse();
    }

    private static boolean draft(CandidateScorecard scorecard, List<CriterionScore> scores, ScorecardReport report,
                                 Instant at) {
        return scorecard.applyAiDraft(scores, report, null, at);
    }

    private static CandidateScorecard scorecard() {
        Person person = Person.founded(UUID.randomUUID(), UUID.randomUUID(), CandidateSource.MANUAL, details());
        Candidate candidate = Candidate.mapped(UUID.randomUUID(), UUID.randomUUID(), null, TriageCompanyStatus.IN_UNIVERSE, person,
                CandidateSource.MANUAL, PipelineTestStatuses.identified(), details());
        return CandidateScorecard.startFor(candidate, UUID.randomUUID());
    }

    private static CandidateDetails details() {
        return new CandidateDetails("Sample Person", null, null, null, null, null, null, null, null,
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
