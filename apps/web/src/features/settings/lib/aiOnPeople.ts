import type { AiControls } from "../../workspace/api/types";

export const AI_SWITCHES: readonly { key: keyof AiControls; label: string; description: string }[] = [
  {
    key: "draftAssessments",
    label: "Draft assessments with AI",
    description: "Let Assess with AI draft scores and a report against the position's brief for a consultant to review.",
  },
  {
    key: "enrichAutomatically",
    label: "AI-enrich on capture",
    description: "Suggest missing background as soon as a candidate is captured or sourced, without anyone asking.",
  },
];
