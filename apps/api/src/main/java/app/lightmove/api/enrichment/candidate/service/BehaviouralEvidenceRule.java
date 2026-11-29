package app.lightmove.api.enrichment.candidate.service;

import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.EvidenceSource;
import app.lightmove.api.candidate.model.ReportSectionEvidence;
import app.lightmove.api.common.constant.CompetencyPanel;
import app.lightmove.api.position.model.BriefCompetency;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Counsel decision C5 (#1469), held by the server whatever the model answered: behaviour is scored and written only
 * from what a note or a call transcript records, never read from a career history. A cited id the material did not
 * hold is dropped first. A behavioural competency, or the working style or motivation section, left with no note or
 * call behind it holds nothing and is marked insufficient evidence; anything else left with no source at all is no
 * draft.
 */
final class BehaviouralEvidenceRule {

    static final Set<ScorecardReportSection> BEHAVIOURAL_SECTIONS =
            Set.of(ScorecardReportSection.WORKING_STYLE, ScorecardReportSection.MOTIVATION);

    private final Map<String, EvidenceSource> citable;
    private final boolean materialSpeaksToBehaviour;

    BehaviouralEvidenceRule(MaterialText material) {
        this.citable = material.citable();
        this.materialSpeaksToBehaviour = material.speaksToBehaviour();
    }

    /** Empty when the answer is no draft at all; an insufficient-evidence mark is a draft. */
    Optional<CriterionScore> scoreOf(BriefCompetency competency, Integer score, String evidence, List<String> cited,
                                     boolean saidInsufficient) {
        List<EvidenceSource> sources = resolved(cited);
        if (competency.panel() == CompetencyPanel.BEHAVIOURAL) {
            List<EvidenceSource> behavioural = speakingToBehaviour(sources);
            if (saidInsufficient || score == null || behavioural.isEmpty()) {
                return Optional.of(lackingEvidenceFor(competency));
            }
            return Optional.of(new CriterionScore(competency.panel(), competency.name(), competency.weight(), score,
                    evidence, behavioural, false));
        }
        CriterionScore drafted = new CriterionScore(competency.panel(), competency.name(), competency.weight(),
                score, evidence, sources, false);
        return sources.isEmpty() || drafted.holdsNothing() ? Optional.empty() : Optional.of(drafted);
    }

    static CriterionScore lackingEvidenceFor(BriefCompetency competency) {
        return CriterionScore.lackingEvidence(competency.panel(), competency.name(), competency.weight());
    }

    /** The section's text as it may be written, null for none; {@code evidence} carries why. */
    ReportSectionDraft sectionOf(ScorecardReportSection section, String text, List<String> cited) {
        List<EvidenceSource> sources = resolved(cited);
        if (BEHAVIOURAL_SECTIONS.contains(section)) {
            List<EvidenceSource> behavioural = speakingToBehaviour(sources);
            return text == null || behavioural.isEmpty()
                    ? new ReportSectionDraft(null, ReportSectionEvidence.lacking(section))
                    : new ReportSectionDraft(text, new ReportSectionEvidence(section, behavioural, false));
        }
        return text == null || sources.isEmpty()
                ? new ReportSectionDraft(null, ReportSectionEvidence.none(section))
                : new ReportSectionDraft(text, new ReportSectionEvidence(section, sources, false));
    }

    boolean materialSpeaksToBehaviour() {
        return materialSpeaksToBehaviour;
    }

    private List<EvidenceSource> resolved(List<String> cited) {
        Map<String, EvidenceSource> kept = new LinkedHashMap<>();
        for (String id : cited == null ? List.<String>of() : cited) {
            String normalised = id == null ? null : id.strip().toUpperCase(Locale.ROOT);
            EvidenceSource source = normalised == null ? null : citable.get(normalised);
            if (source != null) {
                kept.putIfAbsent(normalised, source);
            }
        }
        return new ArrayList<>(kept.values());
    }

    private static List<EvidenceSource> speakingToBehaviour(List<EvidenceSource> sources) {
        return sources.stream().filter(source -> source.kind().evidencesBehaviour()).toList();
    }

    record ReportSectionDraft(String text, ReportSectionEvidence evidence) {}
}
