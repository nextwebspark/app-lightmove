/** A consultant's assessment of one executive against the position's brief. Staff-only. */
export type ScorecardPanel = "technical" | "behavioural";

export type ScorecardStatus = "draft" | "reviewed";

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
  /** Still the AI's draft, untouched by anyone: it wears a sparkle until a consultant changes it. */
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
  /** The report sections still holding the AI's untouched draft. */
  reportAiDrafted: (keyof ScorecardReport)[];
  /** By section, for those the AI drafted or could not: a section with neither is absent. */
  reportEvidence: Partial<Record<keyof ScorecardReport, ReportSectionEvidence>>;
  /** When the AI last drafted it; null when it never has. */
  aiDraftedAt: string | null;
  updatedAt: string | null;
  updatedByName: string | null;
  reviewedAt: string | null;
  reviewedByName: string | null;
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
}
