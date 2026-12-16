package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.CriterionScore;
import app.lightmove.api.candidate.model.ScorecardCriterion;
import app.lightmove.api.candidate.model.ScorecardPanelTally;
import app.lightmove.api.candidate.model.ScorecardTally;
import app.lightmove.api.candidate.model.ScoredCriterion;
import app.lightmove.api.common.constant.CompetencyPanel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * An assessment's arithmetic out of 100, mirrored by the SPA's {@code lib/scorecardScoring.ts}. Weights are normalised
 * per panel; an empty panel gives its share to the other; an unscored criterion earns nothing (an open question, not a zero).
 * Every figure is whole (#1469): a panel's share is split over its criteria in whole points, a criterion's points are
 * rounded, and a panel adds its rounded rows, so a total always reads as the sum of the rows above it.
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
        int[] weights = input.criteria().stream().mapToInt(ScorecardCriterion::weight).toArray();
        int[] weightsInPanel = apportioned(weights, 100);
        int[] maxima = apportioned(weights, input.share());
        List<ScoredCriterion> criteria = new ArrayList<>();
        int points = 0;
        int scoreSum = 0;
        int scored = 0;
        for (int index = 0; index < weights.length; index++) {
            ScorecardCriterion criterion = input.criteria().get(index);
            int weightInPanel = weightsInPanel[index];
            int maxPoints = maxima[index];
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

    /**
     * {@code total} split over the weights in whole parts that add up to it exactly: each takes its floor, and what is
     * left goes one apiece to the largest remainders, the earlier criterion first on a tie. Plain rounding would let
     * three equal criteria be worth 33 each, and a perfect score read 99. A panel weighing nothing splits evenly.
     */
    static int[] apportioned(int[] weights, int total) {
        int count = weights.length;
        int weightSum = Arrays.stream(weights).sum();
        long[] numerators = new long[count];
        long denominator = weightSum == 0 ? count : weightSum;
        int[] parts = new int[count];
        int given = 0;
        for (int index = 0; index < count; index++) {
            numerators[index] = (long) (weightSum == 0 ? 1 : weights[index]) * total;
            parts[index] = (int) (numerators[index] / denominator);
            given += parts[index];
        }
        Integer[] byRemainder = new Integer[count];
        for (int index = 0; index < count; index++) {
            byRemainder[index] = index;
        }
        Arrays.sort(byRemainder, Comparator.comparingLong((Integer index) -> numerators[index] % denominator)
                .reversed()
                .thenComparingInt(index -> index));
        for (int step = 0; step < total - given && step < count; step++) {
            parts[byRemainder[step]]++;
        }
        return parts;
    }

    // Each figure is one division of whole numbers before it is rounded, so a half lands the same way here and in the
    // SPA's mirror, where a product of decimals can fall a hair either side of it.
    private static int whole(double value) {
        return (int) Math.round(value);
    }

    private record PanelInput(CompetencyPanel panel, List<ScorecardCriterion> criteria, int share) {}
}
