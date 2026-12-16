package app.lightmove.api.enrichment.candidate.service;

import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.EvidenceSource;
import app.lightmove.api.candidate.model.ReportSectionEvidence;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.position.model.BriefCompetency;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Counsel decision C5 (#1469), held by the server whatever the model answered: behaviour is scored and written only
 * from what a note or a call transcript records, never read from a career history. A cited id the material did not
 * hold is dropped first. A behavioural competency, or the working style or motivation section, left with no note or
 * call behind it holds nothing and is marked insufficient evidence; anything else left with no source at all, or a
 * technical competency the model itself said it lacked evidence for, is no draft.
 */
final class BehaviouralEvidenceRule {

    static final Set<ScorecardReportSection> BEHAVIOURAL_SECTIONS =
            Set.of(ScorecardReportSection.WORKING_STYLE, ScorecardReportSection.MOTIVATION);

    private final MaterialText material;

    BehaviouralEvidenceRule(MaterialText material) {
        this.material = material;
    }

    /** Empty when the answer is no draft at all; an insufficient-evidence mark is a draft. */
    Optional<CriterionScore> scoreOf(BriefCompetency competency, Integer score, String evidence, List<String> cited,
                                     boolean saidInsufficient) {
        List<EvidenceSource> sources = material.sourcesOf(cited);
        if (competency.panel() == CompetencyPanel.BEHAVIOURAL) {
            List<EvidenceSource> behavioural = MaterialText.speakingToBehaviour(sources);
            if (saidInsufficient || score == null || behavioural.isEmpty()) {
                return Optional.of(lackingEvidenceFor(competency));
            }
            return Optional.of(new CriterionScore(competency.panel(), competency.name(), competency.weight(), score,
                    evidence, behavioural, false));
        }
        CriterionScore drafted = new CriterionScore(competency.panel(), competency.name(), competency.weight(),
                score, evidence, sources, false);
        return saidInsufficient || sources.isEmpty() || drafted.holdsNothing() ? Optional.empty()
                : Optional.of(drafted);
    }

    static CriterionScore lackingEvidenceFor(BriefCompetency competency) {
        return CriterionScore.lackingEvidence(competency.panel(), competency.name(), competency.weight());
    }

    /** The section's text as it may be written, null for none; {@code evidence} carries why. */
    ReportSectionDraft sectionOf(ScorecardReportSection section, String text, List<String> cited) {
        List<EvidenceSource> sources = material.sourcesOf(cited);
        if (BEHAVIOURAL_SECTIONS.contains(section)) {
            List<EvidenceSource> behavioural = MaterialText.speakingToBehaviour(sources);
            return text == null || behavioural.isEmpty()
                    ? new ReportSectionDraft(null, ReportSectionEvidence.lacking(section))
                    : new ReportSectionDraft(text, new ReportSectionEvidence(section, behavioural, false));
        }
        return text == null || sources.isEmpty()
                ? new ReportSectionDraft(null, ReportSectionEvidence.none(section))
                : new ReportSectionDraft(text, new ReportSectionEvidence(section, sources, false));
    }

    boolean materialSpeaksToBehaviour() {
        return material.speaksToBehaviour();
    }

    record ReportSectionDraft(String text, ReportSectionEvidence evidence) {}
}
