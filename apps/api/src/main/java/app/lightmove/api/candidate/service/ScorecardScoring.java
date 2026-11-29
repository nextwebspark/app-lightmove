package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.ScorecardCriterion;
import app.lightmove.api.candidate.model.ScorecardPanelTally;
import app.lightmove.api.candidate.model.ScorecardTally;
import app.lightmove.api.candidate.model.ScoredCriterion;
import app.lightmove.api.common.constant.CompetencyPanel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * An assessment's arithmetic out of 100, mirrored by the SPA's {@code lib/scorecardScoring.ts}. Weights are normalised
 * per panel; an empty panel gives its share to the other; an unscored criterion earns nothing (an open question, not a zero).
 * Every figure is whole (#1469): a criterion's points are rounded and a panel adds its rounded rows, so a total always
 * reads as the sum of the rows above it.
 */
final class ScorecardScoring {

    private ScorecardScoring() {}

    static ScorecardTally tally(List<ScorecardCriterion> brief, int technicalShare, List<CriterionScore> stored) {
        Map<String, CriterionScore> scoreByKey = stored.stream()
                .collect(Collectors.toMap(CriterionScore::matchKey, Function.identity(), (first, second) -> first));
        List<ScorecardCriterion> technical = ofPanel(brief, CompetencyPanel.TECHNICAL);
        List<ScorecardCriterion> behavioural = ofPanel(brief, CompetencyPanel.BEHAVIOURAL);
        int clampedShare = Math.clamp(technicalShare, 0, 100);
        int technicalPart = technical.isEmpty() ? 0 : behavioural.isEmpty() ? 100 : clampedShare;
        int behaviouralPart = behavioural.isEmpty() ? 0 : 100 - technicalPart;

        List<ScorecardPanelTally> panels = new ArrayList<>();
        int overall = 0;
        int scoredCount = 0;
        for (var panel : List.of(
                new PanelInput(CompetencyPanel.TECHNICAL, technical, technicalPart),
                new PanelInput(CompetencyPanel.BEHAVIOURAL, behavioural, behaviouralPart))) {
            ScorecardPanelTally tallied = tallyPanel(panel, scoreByKey);
            panels.add(tallied);
            overall += tallied.points();
            scoredCount += tallied.scoredCount();
        }

        Set<String> briefKeys = brief.stream().map(ScorecardCriterion::matchKey).collect(Collectors.toSet());
        List<CriterionScore> retired = stored.stream()
                .filter(score -> !briefKeys.contains(score.matchKey()))
                .filter(score -> !score.holdsNothing())
                .toList();
        return new ScorecardTally(overall, scoredCount, brief.size(), panels, retired);
    }

    private static ScorecardPanelTally tallyPanel(PanelInput input, Map<String, CriterionScore> scoreByKey) {
        int weightSum = input.criteria().stream().mapToInt(ScorecardCriterion::weight).sum();
        int count = input.criteria().size();
        List<ScoredCriterion> criteria = new ArrayList<>();
        int points = 0;
        int scoreSum = 0;
        int scored = 0;
        for (ScorecardCriterion criterion : input.criteria()) {
            int weightInPanel = weightSum == 0 ? whole(100.0 / count) : whole(100.0 * criterion.weight() / weightSum);
            int maxPoints = weightSum == 0 ? whole((double) input.share() / count)
                    : whole((double) criterion.weight() * input.share() / weightSum);
            CriterionScore given = scoreByKey.get(criterion.matchKey());
            Integer score = given == null ? null : given.score();
            int earned = score == null ? 0 : whole(score * maxPoints / 10.0);
            if (score != null) {
                scoreSum += score;
                scored++;
            }
            points += earned;
            criteria.add(new ScoredCriterion(criterion.panel(), criterion.name(), criterion.description(),
                    criterion.weight(), weightInPanel, maxPoints, score, earned,
                    given == null ? null : given.evidence(), given == null ? List.of() : given.sources(),
                    given != null && given.insufficientEvidence()));
        }
        Integer average = scored == 0 ? null : whole((double) scoreSum / scored);
        return new ScorecardPanelTally(input.panel(), input.share(), points, average, scored, criteria);
    }

    private static List<ScorecardCriterion> ofPanel(List<ScorecardCriterion> brief, CompetencyPanel panel) {
        return brief.stream().filter(criterion -> criterion.panel() == panel).toList();
    }

    // Each figure is one division of whole numbers before it is rounded, so a half lands the same way here and in the
    // SPA's mirror, where a product of decimals can fall a hair either side of it.
    private static int whole(double value) {
        return (int) Math.round(value);
    }

    private record PanelInput(CompetencyPanel panel, List<ScorecardCriterion> criteria, int share) {}
}
