import type { TriageCompanyStatus } from "../../triage/api/types";

/**
 * A universe company carries its account id; one researched on LinkedIn carries its slug instead.
 * `operates` names the global brand a local partner runs. `stage` is where the mandate already held
 * it when the card was made; such a company is shown but not offered for filing.
 */
export type ProposedCompany = {
  apolloAccountId: string | null;
  linkedinSlug?: string | null;
  companyName: string;
  country: string | null;
  employees: number | null;
  logoUrl: string | null;
  operates?: string | null;
  stage?: TriageCompanyStatus | null;
};

/** How the card and an accept name a company: its account id, else its LinkedIn slug. */
export function companyKey(company: ProposedCompany): string {
  return company.apolloAccountId ?? company.linkedinSlug ?? company.companyName;
}

/** The company card an answer carried. */
export type AssistantProposal = {
  title: string;
  companies: ProposedCompany[];
};

/** What was filed from a card. A null status means the default stage, in universe. */
export type ProposalOutcome = {
  status: TriageCompanyStatus | null;
  added: number;
  skipped: number;
};

/** One thing the assistant did while answering, e.g. a search and how many it matched. */
export type AssistantStep = {
  label: string;
  detail: string | null;
};

/** A step as it arrives while the answer is still being worked out. */
export type LiveStep = AssistantStep & {
  index: number;
  done: boolean;
};

/** One choice under a question the assistant asked. */
export type AssistantQuestionOption = {
  label: string;
  description: string;
};

/** A clarifying question an answer asked instead of answering; the consultant's choices are the next question. */
export type AssistantQuestion = {
  question: string;
  header: string;
  options: AssistantQuestionOption[];
  multiSelect: boolean;
};

export type AssistantTurn = {
  id: string;
  threadId: string;
  question: string;
  answer: string;
  steps: AssistantStep[];
  proposal: AssistantProposal | null;
  questions?: AssistantQuestion[];
  proposalAccepted: ProposalOutcome | null;
  /** Changes the answer proposed; nothing is changed until the consultant confirms them. */
  proposedChanges?: ProposedChange[];
  /** What became of the confirmed changes; null until confirmed. */
  changesApplied?: ChangesOutcome | null;
  /** Links under the answer to the screen for what the assistant may not do; built by the server, never the model. */
  handoffs?: AssistantHandoff[];
  /** The asker's own thumb on the answer; null until they rate it. */
  feedback?: AnswerRating | null;
  feedbackReason?: string | null;
  createdAt: string;
};

export type AnswerRating = "HELPFUL" | "UNHELPFUL";

export type ProposedChange = {
  /** The capability that runs it once confirmed, such as `candidates.change_status`. */
  capability: string;
  targetId: string;
  targetName: string;
  /** The status key or the stage the change moves to. */
  value: string;
  summary: string;
};

export type ConfirmedChange = { index: number; reasonId?: string; note?: string };

export type AppliedChange = { index: number; applied: boolean; refusedCode: string | null };

export type ChangesOutcome = { results: AppliedChange[]; complete: boolean };

export type AssistantHandoff = { action: string; label: string; url: string };

export type AssistantThreadSummary = {
  id: string;
  title: string;
  updatedAt: string;
};

export type AssistantThread = {
  id: string;
  title: string;
  projectId: string | null;
  turns: AssistantTurn[];
};

/** A question the empty chat offers: the firm's own sector, a sector beside it, or its size. */
export type AssistantStarter = {
  kind: "SECTOR" | "ADJACENT" | "SIZE";
  prompt: string;
};

/** `sectorAssumed` means nothing records the firm's sector and the starters are retail's. */
export type AssistantStarters = {
  sectorAssumed: boolean;
  starters: AssistantStarter[];
};
