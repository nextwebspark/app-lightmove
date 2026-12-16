package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.candidate.model.CandidateAssessmentAiDecision;
import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.ScorecardCriterion;
import app.lightmove.api.common.constant.CompetencyPanel;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One line of the AI decisions log: what the AI drafted on a score or section, what a person did with it, who and when.
 * Staff-only. {@code decidedByName} is named as the colleague stands today, never stored.
 *
 * @param panel     the criterion's panel, null for a report section
 * @param criterion the criterion's name as the brief or the assessment spells it, null for a report section
 * @param section   the report section, null for a criterion
 * @param outcome   {@code kept}, {@code changed}, {@code cleared}, or {@code scored}: a person scored a criterion the AI
 *                  found too little evidence for, which is no AI draft and never counted as one
 */
public record AssessmentAiDecisionResponse(
        String key,
        String panel,
        String criterion,
        String section,
        String outcome,
        Integer aiScore,
        Integer finalScore,
        Instant draftedAt,
        Instant decidedAt,
        String decidedByName
) {

    /**
     * {@code spelledAs} from {@link #spellingsOf}; a criterion neither the brief nor the assessment still holds reads
     * its panel and name off the key.
     */
    public static AssessmentAiDecisionResponse of(CandidateAssessmentAiDecision row,
                                                  Map<String, CriterionScore> spelledAs, Map<UUID, String> nameOf) {
        String key = row.getDraftKey();
        ScorecardReportSection section = ScorecardReportSection.ofDraftKey(key).orElse(null);
        CriterionScore criterion = section == null ? spelledAs.get(key) : null;
        String panel = section != null ? null : criterion != null ? criterion.panel().value() : panelOf(key);
        String name = section != null ? null
                : criterion != null ? criterion.name() : key.substring(key.indexOf(':') + 1);
        return new AssessmentAiDecisionResponse(key, panel, name, section == null ? null : section.value(),
                row.getOutcome().value(), row.getAiScore(), row.getFinalScore(), row.getDraftedAt(),
                row.getDecidedAt(), row.getDecidedBy() == null ? null : nameOf.get(row.getDecidedBy()));
    }

    /** Each criterion by its key as the brief spells it today, else as the assessment holds it. */
    public static Map<String, CriterionScore> spellingsOf(List<ScorecardCriterion> brief, List<CriterionScore> held) {
        Map<String, CriterionScore> byKey = new LinkedHashMap<>();
        brief.forEach(criterion -> byKey.putIfAbsent(criterion.matchKey(),
                new CriterionScore(criterion.panel(), criterion.name(), criterion.weight(), null, null)));
        held.forEach(score -> byKey.putIfAbsent(score.matchKey(), score));
        return byKey;
    }

    private static String panelOf(String key) {
        int colon = key.indexOf(':');
        return colon < 0 ? null : Arrays.stream(CompetencyPanel.values())
                .filter(panel -> panel.name().equals(key.substring(0, colon)))
                .map(CompetencyPanel::value)
                .findFirst()
                .orElse(null);
    }
}
