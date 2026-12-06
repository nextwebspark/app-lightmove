import type { CandidateScorecard } from "../../candidates/api/scorecardTypes";
import { EmptyLine } from "./ReviewRows";
import { confidentialReportsWording } from "../wording";

/** The competency scores as the Assessment tab holds them now, read-only: the report follows that tab. */
export function ReportCompetencies({ scorecard }: { scorecard: CandidateScorecard | undefined }) {
  const panels = (scorecard?.panels ?? []).filter((panel) => panel.criteria.length > 0);
  if (!scorecard || scorecard.scoredCount === 0) {
    return <EmptyLine>{confidentialReportsWording.text("reportCompetencies.nothingIsScoredOnThe")}</EmptyLine>;
  }
  return (
    <>
      <p className="mt-2 text-meta text-u-text3">
        {confidentialReportsWording.text("reportCompetencies.fromTheAssessmentTabAs")}
      </p>
      {panels.map((panel) => (
        <div key={panel.panel} className="mt-3">
          <div className="mb-1.5 font-mono type-micro-label text-u-text3">
            {panel.panel === "technical" ? "Technical" : "Behavioural"} · {panel.share}%
          </div>
          {panel.criteria.map((criterion) => (
            <div
              key={criterion.name}
              className="grid grid-cols-[minmax(0,1fr)_44px_120px_52px] items-center gap-2.5 border-t border-u-border py-1.5"
            >
              <span className="truncate text-note font-medium text-u-text">{criterion.name}</span>
              <span className="font-mono text-meta text-u-text3">{Math.round(criterion.weightInPanel)}%</span>
              <span aria-hidden="true" className="block h-1.5 rounded-full bg-u-raised">
                <span
                  className="block h-full rounded-full bg-u-accent"
                  style={{ width: `${(criterion.score ?? 0) * 10}%` }}
                />
              </span>
              <span className="text-end font-mono text-meta font-semibold text-u-text">
                {criterion.score === null ? "—" : `${criterion.score} / 10`}
              </span>
            </div>
          ))}
        </div>
      ))}
    </>
  );
}
