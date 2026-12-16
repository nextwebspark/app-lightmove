import type { AiControls } from "../../workspace/api/types";

export const AI_SWITCHES: readonly { key: keyof AiControls; label: string; description: string }[] = [
  {
    key: "draftAssessments",
    label: "Draft assessments with AI",
    description: "Drafts scores and a report against the brief.",
  },
  {
    key: "enrichAutomatically",
    label: "AI-enrich on capture",
    description: "Suggests missing details when a candidate is captured.",
  },
];
