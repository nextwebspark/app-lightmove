package app.lightmove.api.enrichment.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.PersonDocumentCategory;
import app.lightmove.api.candidate.constant.PersonNoteKind;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.NoteOnFile;
import app.lightmove.api.candidate.model.ReportSectionEvidence;
import app.lightmove.api.candidate.model.SpokenLine;
import app.lightmove.api.candidate.model.TranscriptOnFile;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.position.model.BriefCompetency;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** #1469, counsel decision C5: behaviour is drafted only from what a note or a call records. */
class BehaviouralEvidenceRuleTest {

    private static final BriefCompetency LEADING_CHANGE =
            new BriefCompetency(CompetencyPanel.BEHAVIOURAL, "Leading change", null, 60);
    private static final BriefCompetency CAPITAL_MARKETS =
            new BriefCompetency(CompetencyPanel.TECHNICAL, "Capital markets", null, 50);
    private static final Instant WRITTEN = Instant.parse("2026-10-14T09:00:00Z");

    private static final MaterialText MATERIAL = CandidateMaterialReader.withCalls(CandidateMaterialReader.written(
            List.of(new NoteOnFile(null, PersonNoteKind.GENERAL, WRITTEN, null, "Took the team through a merger.",
                    null)),
            List.of(new DocumentToRead(null, "CV", PersonDocumentCategory.CV, null, maxCharacters -> "Led the IPO."))),
            List.of(new TranscriptOnFile(null, "Interview", WRITTEN, List.of(
                    new SpokenLine(WRITTEN.plusSeconds(30), "Layla Haddad", "I moved both teams.", false)))));

    private final BehaviouralEvidenceRule rule = new BehaviouralEvidenceRule(MATERIAL);

    @Test
    @DisplayName("a behavioural score resting on the profile or a CV alone is insufficient evidence, and holds nothing")
    void profileOnlyBehaviourLacksEvidence() {
        CriterionScore ruled = rule.scoreOf(LEADING_CHANGE, 7, "Inferred from two promotions.", List.of("P", "D1"),
                false).orElseThrow();

        assertThat(ruled).isEqualTo(CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Leading change",
                60));
        assertThat(ruled.holdsNothing()).isTrue();
    }

    @Test
    @DisplayName("a note behind a behavioural score keeps it, citing the note alone")
    void aNoteKeepsBehaviour() {
        CriterionScore ruled = rule.scoreOf(LEADING_CHANGE, 7, "A note records the merger.", List.of("n1", "P"),
                false).orElseThrow();

        assertThat(ruled.score()).isEqualTo(7);
        assertThat(ruled.insufficientEvidence()).isFalse();
        assertThat(ruled.sources()).containsExactly(MATERIAL.sources().get("N1"));
    }

    @Test
    @DisplayName("a call transcript behind a behavioural score keeps it")
    void aTranscriptKeepsBehaviour() {
        CriterionScore ruled = rule.scoreOf(LEADING_CHANGE, 8, "On the call she moved both teams.", List.of("T1"),
                false).orElseThrow();

        assertThat(ruled.score()).isEqualTo(8);
        assertThat(ruled.sources()).containsExactly(MATERIAL.sources().get("T1"));
    }

    @Test
    @DisplayName("an id the material never held is dropped, so a behavioural score citing only one lacks evidence")
    void anUnknownIdIsDropped() {
        assertThat(rule.scoreOf(LEADING_CHANGE, 8, "A note records it.", List.of("N7", "T3"), false).orElseThrow()
                .insufficientEvidence()).isTrue();
        assertThat(rule.scoreOf(CAPITAL_MARKETS, 8, "The CV states it.", List.of("D1", "D9"), false).orElseThrow()
                .sources()).containsExactly(MATERIAL.sources().get("D1"));
    }

    @Test
    @DisplayName("a technical score may rest on the profile; one citing nothing the input held is no draft")
    void technicalFromTheProfileIsKept() {
        CriterionScore ruled = rule.scoreOf(CAPITAL_MARKETS, 6, "Inferred from the profile.", List.of("P"), false)
                .orElseThrow();

        assertThat(ruled.score()).isEqualTo(6);
        assertThat(ruled.sources()).containsExactly(MaterialText.PROFILE);
        assertThat(rule.scoreOf(CAPITAL_MARKETS, 6, "Inferred.", List.of("X1"), false)).isEmpty();
        assertThat(rule.scoreOf(CAPITAL_MARKETS, 6, "Inferred.", null, false)).isEmpty();
    }

    @Test
    @DisplayName("the model's own insufficient-evidence answer for a behavioural score is taken, a score beside it "
            + "never")
    void theModelsInsufficientEvidenceIsTaken() {
        assertThat(rule.scoreOf(LEADING_CHANGE, 6, "A note records it.", List.of("N1"), true).orElseThrow()
                .insufficientEvidence()).isTrue();
        assertThat(rule.scoreOf(LEADING_CHANGE, null, "A note mentions it.", List.of("N1"), false).orElseThrow()
                .insufficientEvidence()).as("a behavioural item is scored or it lacks evidence").isTrue();
    }

    @Test
    @DisplayName("a technical score the model itself says lacks evidence is no draft, whatever it cites")
    void aTechnicalScoreTheModelDoubtsIsNoDraft() {
        assertThat(rule.scoreOf(CAPITAL_MARKETS, 6, "The CV states it.", List.of("D1"), true)).isEmpty();
    }

    @Test
    @DisplayName("working style and motivation are written only from a note or a call; the other sections from any "
            + "source")
    void sectionsFollowTheSameRule() {
        BehaviouralEvidenceRule.ReportSectionDraft fromProfile =
                rule.sectionOf(ScorecardReportSection.WORKING_STYLE, "Likely collaborative.", List.of("P"));
        BehaviouralEvidenceRule.ReportSectionDraft fromCall =
                rule.sectionOf(ScorecardReportSection.MOTIVATION, "Wants group scope.", List.of("T1", "P"));
        BehaviouralEvidenceRule.ReportSectionDraft career =
                rule.sectionOf(ScorecardReportSection.CAREER_SUMMARY, "Finance chief.", List.of("P"));
        BehaviouralEvidenceRule.ReportSectionDraft uncited =
                rule.sectionOf(ScorecardReportSection.CONCERNS, "Reporting is unproven.", List.of());

        assertThat(fromProfile.text()).isNull();
        assertThat(fromProfile.evidence())
                .isEqualTo(ReportSectionEvidence.lacking(ScorecardReportSection.WORKING_STYLE));
        assertThat(fromCall.text()).isEqualTo("Wants group scope.");
        assertThat(fromCall.evidence().sources()).containsExactly(MATERIAL.sources().get("T1"));
        assertThat(career.evidence().sources()).containsExactly(MaterialText.PROFILE);
        assertThat(uncited.text()).isNull();
        assertThat(uncited.evidence().saysNothing()).isTrue();
    }
}
