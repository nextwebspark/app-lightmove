import type { ScorecardCriterion, ScorecardPanel, ScorecardPanelTally } from "../api/scorecardTypes";

/**
 * The server's `ScorecardScoring`, drawn while a stepper moves: each panel carries its share of the 100, split over
 * its criteria in whole points that add up to it, a 10 earns all of a criterion's, and an unscored criterion earns
 * nothing. Every figure is whole (#1469) and a panel adds its rounded rows, so a total always reads as the sum of the
 * rows above it. Worked from the integer weights and share, so the live total and the saved one never differ.
 */
export interface LiveTally {
  overall: number;
  scoredCount: number;
  criteriaCount: number;
  panels: LivePanel[];
}

export interface LivePanel {
  panel: ScorecardPanel;
  share: number;
  points: number;
  average: number | null;
  scoredCount: number;
  criteria: (ScorecardCriterion & { score: number | null; points: number })[];
}

export function criterionKey(panel: ScorecardPanel, name: string): string {
  return `${panel}:${name.trim().toLowerCase()}`;
}

export function tallyOf(panels: readonly ScorecardPanelTally[], scoreOf: (key: string) => number | null): LiveTally {
  let overall = 0;
  let scoredCount = 0;
  let criteriaCount = 0;
  const live = panels.map((panel) => {
    let points = 0;
    let sum = 0;
    let scored = 0;
    const weights = panel.criteria.map((criterion) => criterion.weight);
    const weightsInPanel = apportioned(weights, 100);
    const maxima = apportioned(weights, panel.share);
    const criteria = panel.criteria.map((criterion, index) => {
      const score = scoreOf(criterionKey(criterion.panel, criterion.name));
      const maxPoints = maxima[index];
      const earned = score === null ? 0 : Math.round((score * maxPoints) / 10);
      if (score !== null) {
        sum += score;
        scored += 1;
      }
      points += earned;
      return { ...criterion, weightInPanel: weightsInPanel[index], maxPoints, score, points: earned };
    });
    overall += points;
    scoredCount += scored;
    criteriaCount += criteria.length;
    return {
      panel: panel.panel,
      share: panel.share,
      points,
      average: scored === 0 ? null : Math.round(sum / scored),
      scoredCount: scored,
      criteria,
    };
  });
  return { overall, scoredCount, criteriaCount, panels: live };
}

/**
 * `total` split over the weights in whole parts that add up to it exactly: each takes its floor, and what is left goes
 * one apiece to the largest remainders, the earlier first on a tie — the server's `ScorecardScoring.apportioned`. A
 * panel weighing nothing splits evenly.
 */
export function apportioned(weights: readonly number[], total: number): number[] {
  const weightSum = weights.reduce((sum, weight) => sum + weight, 0);
  const denominator = weightSum === 0 ? weights.length : weightSum;
  const numerators = weights.map((weight) => (weightSum === 0 ? 1 : weight) * total);
  const parts = numerators.map((numerator) => Math.floor(numerator / denominator));
  const left = total - parts.reduce((sum, part) => sum + part, 0);
  numerators
    .map((numerator, index) => ({ index, remainder: numerator % denominator }))
    .sort((a, b) => b.remainder - a.remainder || a.index - b.index)
    .slice(0, Math.max(0, left))
    .forEach(({ index }) => {
      parts[index] += 1;
    });
  return parts;
}

/**
 * A criterion's part of its panel, out of 100: its weight over the panel's, split evenly when the panel weighs
 * nothing. The Ranking chapter reweighs with it unrounded, and rounds only what it shows.
 */
export function partOfPanel(weight: number, panelWeight: number, panelSize: number): number {
  return panelWeight === 0 ? 100 / panelSize : (100 * weight) / panelWeight;
}
