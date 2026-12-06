/** A consultant's assessment of one executive against the position's brief. Staff-only. */
export type ScorecardPanel = "technical" | "behavioural";

export type ScorecardStatus = "draft" | "reviewed";

/**
 * Whether Assess with AI would draft anything, as the server reads it: something is open, every score and section is
 * the team's, or what is open the AI has already read with nothing filed on the executive since.
 */
export type AiDrafting = "open" | "nothing_left" | "nothing_new";

export type EvidenceSourceKind = "profile" | "note" | "transcript" | "document";

/**
 * One piece of material an AI draft rests on, as its Sources chip names it ("Note · Yara Haddad", 16 Sep). The label
 * is named as the note's author and the document stand today: "Note" or "Document" once either is gone.
 */
export interface EvidenceSource {
  kind: EvidenceSourceKind;
  /** The note's, meeting's or document's id; null for the profile. */
  refId: string | null;
  label: string;
  /** When the note was written, the call held or the file uploaded; null for the profile. */
  at: string | null;
}

export interface ScorecardCriterion {
  /** What a save's `keep` names it by, and what its lines in the AI decisions log carry. */
  key: string;
  panel: ScorecardPanel;
  name: string;
  /** The brief's own words for what it measures; null on a retired criterion. */
  description: string | null;
  weight: number;
  /** Its weight's part of its panel, 0–100. */
  weightInPanel: number;
  /** What a 10 earns, out of the assessment's 100. */
  maxPoints: number;
  /** 0–10, or null: not scored yet, which is an open question rather than a zero. */
  score: number | null;
  points: number;
  evidence: string | null;
  /** Still the AI's draft: a person keeps, changes or clears it before the assessment can be submitted. */
  aiDrafted: boolean;
  /** What the AI drafted the held value from; empty once a person has changed it. */
  sources: EvidenceSource[];
  /** The AI was not allowed to score it: no note or call speaks to this behavioural competency. */
  insufficientEvidence: boolean;
}

export interface ScorecardPanelTally {
  panel: ScorecardPanel;
  /** The panel's part of the assessment's 100: what a 10 on every criterion earns. */
  share: number;
  points: number;
  average: number | null;
  scoredCount: number;
  criteria: ScorecardCriterion[];
}

export interface ScorecardReport {
  careerSummary: string | null;
  coreValue: string | null;
  concerns: string | null;
  workingStyle: string | null;
  motivation: string | null;
}

/** What an AI-drafted section rests on, or that the AI had too little evidence to draft it. */
export interface ReportSectionEvidence {
  sources: EvidenceSource[];
  insufficientEvidence: boolean;
}

export interface CandidateScorecard {
  status: ScorecardStatus;
  /** Null until the first save; sent back with the next one. */
  version: number | null;
  overall: number;
  scoredCount: number;
  criteriaCount: number;
  panels: ScorecardPanelTally[];
  /** Scores given against criteria the brief no longer has: kept and shown, never counted. */
  retired: ScorecardCriterion[];
  report: ScorecardReport;
  /** The report sections still holding the AI's draft, waiting for a person to keep, change or clear it. */
  reportAiDrafted: (keyof ScorecardReport)[];
  /** By section, for those the AI drafted or could not: a section with neither is absent. */
  reportEvidence: Partial<Record<keyof ScorecardReport, ReportSectionEvidence>>;
  /** When the AI last drafted it; null when it never has. */
  aiDraftedAt: string | null;
  updatedAt: string | null;
  updatedByName: string | null;
  reviewedAt: string | null;
  reviewedByName: string | null;
  aiDrafting: AiDrafting;
}

/** What a person did with one AI draft; `scored` is a criterion the AI found too little evidence for, scored by hand. */
export type AiDecisionOutcome = "kept" | "changed" | "cleared" | "scored";

/** One line of the AI decisions log, newest first. Staff-only. */
export interface AssessmentAiDecision {
  key: string;
  /** The criterion's panel and name; both null for a report section. */
  panel: ScorecardPanel | null;
  criterion: string | null;
  /** The report section; null for a criterion. */
  section: keyof ScorecardReport | null;
  outcome: AiDecisionOutcome;
  aiScore: number | null;
  finalScore: number | null;
  draftedAt: string | null;
  decidedAt: string;
  /** Named as the colleague stands today; null once they have no name. */
  decidedByName: string | null;
}

export interface CriterionScoreInput {
  panel: ScorecardPanel;
  name: string;
  score: number | null;
  evidence: string | null;
}

export interface SaveScorecardPayload {
  version: number | null;
  scores: CriterionScoreInput[];
  report: ScorecardReport;
  markReviewed: boolean;
  /** The AI drafts this save adopts as they stand, by their `key`: each logged as kept. */
  keep?: string[];
}
