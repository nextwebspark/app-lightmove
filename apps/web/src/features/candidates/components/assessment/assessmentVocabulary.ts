import type { WorkspaceVocabulary } from "../../../workspace/lib/vocabulary";
import type { ScorecardPanel } from "../../api/scorecardTypes";
import type { ReportSection } from "../../lib/useScorecardEditor";

export const PANEL_LOOK: Record<ScorecardPanel, { label: string; dot: string; text: string; tint: string }> = {
  technical: { label: "Technical", dot: "bg-u-inferred", text: "text-u-inferred", tint: "bg-u-inferred-tint" },
  behavioural: { label: "Behavioural", dot: "bg-u-signal", text: "text-u-signal", tint: "bg-u-signal-tint" },
};

export function reportSectionsOf(
  vocabulary: WorkspaceVocabulary,
): readonly { id: ReportSection; title: string; placeholder: string }[] {
  return [
    {
      id: "careerSummary",
      title: "Career summary",
      placeholder: "The arc of their career, as it bears on this role.",
    },
    {
      id: "coreValue",
      title: `Core value to the ${vocabulary.unitLower}`,
      placeholder: "What they would bring that the brief asks for.",
    },
    {
      id: "concerns",
      title: "Concerns / areas to probe",
      placeholder: "Gaps, risks and what to ask at interview.",
    },
    {
      id: "workingStyle",
      title: "Personality & working style",
      placeholder: "How they lead and work with others — what you observed, not inferred.",
    },
    { id: "motivation", title: "Motivation for the role", placeholder: "Why this move, and why now." },
  ];
}
