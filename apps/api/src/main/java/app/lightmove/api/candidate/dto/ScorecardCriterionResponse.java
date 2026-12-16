package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.EvidenceSourceNames;
import app.lightmove.api.candidate.model.ScoredCriterion;
import java.util.List;
import java.util.Set;

/**
 * One criterion as the Assessment tab draws it; a retired one carries no description and counts for nothing.
 *
 * @param key                  what Confirm names it by, and what its lines in the AI decisions log carry
 * @param insufficientEvidence the AI was not allowed to score it: no note or call speaks to a behavioural competency
 */
public record ScorecardCriterionResponse(
        String key,
        String panel,
        String name,
        String description,
        int weight,
        int weightInPanel,
        int maxPoints,
        Integer score,
        int points,
        String evidence,
        boolean aiDrafted,
        List<EvidenceSourceResponse> sources,
        boolean insufficientEvidence
) {

    static ScorecardCriterionResponse of(ScoredCriterion criterion, Set<String> aiDrafted,
                                         EvidenceSourceNames names) {
        String key = CriterionScore.keyOf(criterion.panel(), criterion.name());
        return new ScorecardCriterionResponse(key, criterion.panel().value(), criterion.name(),
                criterion.description(), criterion.weight(), criterion.weightInPanel(), criterion.maxPoints(),
                criterion.score(), criterion.points(), criterion.evidence(),
                aiDrafted.contains(key),
                EvidenceSourceResponse.listOf(criterion.sources(), names), criterion.insufficientEvidence());
    }

    static ScorecardCriterionResponse retired(CriterionScore score, Set<String> aiDrafted,
                                              EvidenceSourceNames names) {
        return new ScorecardCriterionResponse(score.matchKey(), score.panel().value(), score.name(), null, score.weight(), 0, 0,
                score.score(), 0, score.evidence(), aiDrafted.contains(score.matchKey()),
                EvidenceSourceResponse.listOf(score.sources(), names), score.insufficientEvidence());
    }
}
