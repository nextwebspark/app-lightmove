import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { useToast } from "../../../components/ui";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { isBillingRefusal } from "../../billing/lib/billingView";
import { PERSON_TIMELINE_KEY } from "../api/personCrmApi";
import * as scorecardApi from "../api/scorecardApi";
import type {
  AssessmentAiDecision,
  CandidateScorecard,
  EvidenceSource,
  ScorecardCriterion,
  ScorecardReport,
  SaveScorecardPayload,
} from "../api/scorecardTypes";
import { scorecardDraftKey } from "./scorecardDrafts";
import { criterionKey, tallyOf, type LiveTally } from "./scorecardScoring";
import { candidatesWording } from "../wording";

export type ReportSection = keyof ScorecardReport;

/** A report section's key as a save's `keep` and the AI decisions log name it: the server's `report:<section>`. */
export const reportDraftKey = (section: ReportSection) => `report:${section}`;

export const isReportDraftKey = (key: string) => key.startsWith("report:");

const REPORT_SECTIONS: readonly ReportSection[] = [
  "careerSummary",
  "coreValue",
  "concerns",
  "workingStyle",
  "motivation",
];

/**
 * What a person decided about one AI draft in the review: kept as it stands, cleared, or changed to their own score
 * and rationale or their own words.
 */
export type DraftDecision =
  | { kind: "keep" }
  | { kind: "clear" }
  | { kind: "rescore"; score: number; evidence: string }
  | { kind: "rewrite"; text: string };

interface CriterionDraft {
  score: number | null;
  evidence: string;
}

interface ScorecardValues {
  scores: Record<string, CriterionDraft>;
  report: ScorecardReport;
}

/**
 * What the consultant has changed since the read they started from, kept until it is saved. `base` is that read's
 * values, so a refused stale save can be laid over the newer one keeping only what the consultant changed.
 */
interface ScorecardDraft extends ScorecardValues {
  baseVersion: number | null;
  base: ScorecardValues;
}

/**
 * The Assessment tab's state: the saved assessment, and the consultant's unsaved changes over it. Unsaved
 * changes are kept in this tab's session too, so closing the drawer or the page by accident loses nothing —
 * reopening the executive brings them back, marked as restored. A save names the version it started from;
 * a teammate's save, or an AI draft, in between is refused (`CANDIDATE_ASSESSMENT_STALE`) rather than overwritten.
 * Every AI draft gets a person's decision (#1469) in one review: kept, changed or cleared, all written by one save
 * that may also submit. A submit waits until no draft is left, and a reviewed assessment submitted again unchanged is
 * answered as it stands.
 */
export function useScorecardEditor(projectId: string, candidateId: string, enabled: boolean) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const saved = useQuery({
    queryKey: scorecardApi.SCORECARD_KEY(projectId, candidateId),
    queryFn: ({ signal }) => scorecardApi.getScorecard(projectId, candidateId, signal),
    enabled,
  });
  const decisions = useQuery({
    queryKey: scorecardApi.AI_DECISIONS_KEY(projectId, candidateId),
    queryFn: ({ signal }) => scorecardApi.getAiDecisions(projectId, candidateId, signal),
    enabled,
  });
  const [reviewOpen, setReviewOpen] = useState(false);
  const [draft, setDraftState] = useState<ScorecardDraft | null>(() => readStoredDraft(candidateId));
  const latestDraft = useRef(draft);
  const [restored, setRestored] = useState(() => draft !== null);
  const [stale, setStale] = useState(false);

  const setDraft = (next: ScorecardDraft | null) => {
    latestDraft.current = next;
    setDraftState(next);
    storeDraft(candidateId, next);
  };

  const current = (): ScorecardDraft | null => draft ?? (saved.data ? draftOf(saved.data) : null);

  const settle = (answer: CandidateScorecard, markReviewed: boolean) => {
    queryClient.setQueryData(scorecardApi.SCORECARD_KEY(projectId, candidateId), answer);
    void queryClient.invalidateQueries({ queryKey: scorecardApi.AI_DECISIONS_KEY(projectId, candidateId) });
    if (markReviewed) void queryClient.invalidateQueries({ queryKey: PERSON_TIMELINE_KEY(projectId, candidateId) });
    setDraft(null);
    setRestored(false);
    setStale(false);
  };

  const refuse = (error: unknown) => {
    if (codeOf(error) === "CANDIDATE_ASSESSMENT_STALE") {
      setStale(true);
      return;
    }
    if (codeOf(error) === "ASSESSMENT_DRAFT_ALREADY_DECIDED") void saved.refetch();
    toast.error(messageFor(error));
  };

  const saving = useMutation({
    mutationFn: (markReviewed: boolean) => {
      const from = current();
      if (!from || !saved.data) throw new Error("The assessment has not loaded yet");
      return scorecardApi.saveScorecard(projectId, candidateId, payloadOf(saved.data, from, markReviewed, []));
    },
    onSuccess: (answer, markReviewed) => {
      settle(answer, markReviewed);
      toast(markReviewed
        ? candidatesWording.text("useScorecardEditor.assessmentSubmittedToast")
        : candidatesWording.text("useScorecardEditor.assessmentDraftSavedToast"));
    },
    onError: refuse,
  });

  const reviewing = useMutation({
    mutationFn: ({ chosen, markReviewed }: { chosen: Record<string, DraftDecision>; markReviewed: boolean }) => {
      const from = current();
      if (!from || !saved.data) throw new Error("The assessment has not loaded yet");
      const { values, keep } = decided(saved.data, from, chosen);
      return scorecardApi.saveScorecard(projectId, candidateId, payloadOf(saved.data, values, markReviewed, keep));
    },
    onSuccess: (answer, { chosen, markReviewed }) => {
      settle(answer, markReviewed);
      setReviewOpen(false);
      const count = Object.keys(chosen).length;
      toast(
        markReviewed
          ? candidatesWording.text("useScorecardEditor.aiDraftsDecidedAndTheToast")
          : count === 1
            ? candidatesWording.text("useScorecardEditor.decisionSavedToast", { count })
            : candidatesWording.text("useScorecardEditor.decisionsSavedToast", { count }),
      );
    },
    onError: refuse,
  });

  const assessing = useMutation({
    mutationFn: () => scorecardApi.assessWithAi(projectId, candidateId),
    onSuccess: (answer) => {
      queryClient.setQueryData(scorecardApi.SCORECARD_KEY(projectId, candidateId), answer);
      void queryClient.invalidateQueries({ queryKey: PERSON_TIMELINE_KEY(projectId, candidateId) });
      setDraft(null);
      setRestored(false);
      setStale(false);
      if (holdsDrafts(answer)) setReviewOpen(true);
      else toast(candidatesWording.text("useScorecardEditor.theAiFoundTooLittleToast"));
    },
    onError: (error) => {
      if (!isBillingRefusal(error)) toast.error(messageFor(error));
    },
  });

  /** The tab holds still while the AI drafts: an edit made now would be overwritten by its answer. */
  const change = (update: (from: ScorecardDraft) => ScorecardDraft) => {
    const from = current();
    if (from && !assessing.isPending) setDraft(update(from));
  };

  const view = current();
  const scoreOf = (key: string) => view?.scores[key]?.score ?? null;
  const tally: LiveTally | null = saved.data ? tallyOf(saved.data.panels, scoreOf) : null;
  const savedCriterion = (key: string): ScorecardCriterion | undefined =>
    saved.data?.panels
      .flatMap((panel) => panel.criteria)
      .find((criterion) => criterionKey(criterion.panel, criterion.name) === key);
  /** Still what was saved, so what the server said it rests on still holds: a save would keep it. */
  const isAsSaved = (key: string) => {
    const criterion = savedCriterion(key);
    const entry = view?.scores[key];
    return (
      criterion !== undefined &&
      (entry?.score ?? null) === criterion.score &&
      (entry?.evidence ?? "") === (criterion.evidence ?? "")
    );
  };
  const isReportAsSaved = (section: ReportSection) =>
    saved.data !== undefined && (view?.report[section] ?? "") === (saved.data.report[section] ?? "");
  const isAiDrafted = (key: string) => savedCriterion(key)?.aiDrafted === true && isAsSaved(key);
  const isReportAiDrafted = (section: ReportSection) =>
    saved.data?.reportAiDrafted.includes(section) === true && isReportAsSaved(section);
  /**
   * The AI drafts still waiting for a person, in the order the tab draws them: the brief's criteria, those it has since
   * dropped, then the report. One changed here is no longer waiting — the save decides it.
   */
  const pendingDrafts: string[] = saved.data
    ? [
        ...saved.data.panels
          .flatMap((panel) => panel.criteria)
          .filter((criterion) => isAiDrafted(criterionKey(criterion.panel, criterion.name)))
          .map((criterion) => criterion.key),
        ...saved.data.retired.filter((criterion) => criterion.aiDrafted).map((criterion) => criterion.key),
        ...REPORT_SECTIONS.filter(isReportAiDrafted).map(reportDraftKey),
      ]
    : [];
  // A colleague decided the rest: closed now, so it does not spring open again on the next AI draft.
  if (reviewOpen && saved.data && pendingDrafts.length === 0 && !reviewing.isPending) setReviewOpen(false);

  return {
    saved,
    tally,
    aiDrafting: saved.data?.aiDrafting ?? "nothing_left",
    isDirty: draft !== null,
    restored,
    stale,
    isSaving: saving.isPending,
    savingReviewed: saving.isPending && saving.variables === true,
    isAssessing: assessing.isPending,
    isReviewing: reviewing.isPending,
    reviewingSubmit: reviewing.isPending && reviewing.variables?.markReviewed === true,
    /** Whose turn a write is: nothing else may start while one is on its way. */
    isBusy: saving.isPending || assessing.isPending || reviewing.isPending,
    /** Reviewed, and nothing changed here since: submitting again would change nothing. */
    isSubmitted: saved.data?.status === "reviewed" && draft === null && pendingDrafts.length === 0,
    pendingDrafts,
    decisions: decisions.data ?? [],
    /** The log is newest first, so this is the latest decision on `key`. */
    decisionOf: (key: string): AssessmentAiDecision | undefined =>
      decisions.data?.find((decision) => decision.key === key),
    reviewOpen,
    openReview: () => setReviewOpen(true),
    closeReview: () => setReviewOpen(false),
    /** The review's decisions, by draft key, written in one save with whatever else is unsaved here. */
    review: (chosen: Record<string, DraftDecision>, markReviewed: boolean) => reviewing.mutate({ chosen, markReviewed }),
    scoreOf,
    evidenceOf: (key: string) => view?.scores[key]?.evidence ?? "",
    reportOf: (section: ReportSection) => view?.report[section] ?? "",
    /** Still the AI's draft — on file, and not changed here since — so a person has yet to decide it. */
    isAiDrafted,
    isReportAiDrafted,
    /** On file as the AI's draft, but changed here: the save will decide it as changed or cleared. */
    isAiDraftChanged: (key: string) => savedCriterion(key)?.aiDrafted === true && !isAsSaved(key),
    isReportAiDraftChanged: (section: ReportSection) =>
      saved.data?.reportAiDrafted.includes(section) === true && !isReportAsSaved(section),
    /** The AI found too little evidence to score it, and a score was given here, still to be saved. */
    isScoredHere: (key: string) =>
      savedCriterion(key)?.insufficientEvidence === true && (view?.scores[key]?.score ?? null) !== null,
    /** What the AI drafted a score from, while it is still the value on file. */
    sourcesOf: (key: string): readonly EvidenceSource[] =>
      isAsSaved(key) ? (savedCriterion(key)?.sources ?? []) : [],
    /** The AI could not score it, and nobody has since: no note or call speaks to it. */
    lacksEvidence: (key: string) => savedCriterion(key)?.insufficientEvidence === true && isAsSaved(key),
    reportSourcesOf: (section: ReportSection): readonly EvidenceSource[] =>
      isReportAsSaved(section) ? (saved.data?.reportEvidence?.[section]?.sources ?? []) : [],
    reportLacksEvidence: (section: ReportSection) =>
      saved.data?.reportEvidence?.[section]?.insufficientEvidence === true && isReportAsSaved(section),
    setScore: (key: string, score: number | null) =>
      change((from) => ({
        ...from,
        scores: { ...from.scores, [key]: { evidence: from.scores[key]?.evidence ?? "", score } },
      })),
    setEvidence: (key: string, evidence: string) =>
      change((from) => ({
        ...from,
        scores: { ...from.scores, [key]: { score: from.scores[key]?.score ?? null, evidence } },
      })),
    setReport: (section: ReportSection, text: string) =>
      change((from) => ({ ...from, report: { ...from.report, [section]: text } })),
    save: (markReviewed: boolean, onSettled?: () => void) => saving.mutate(markReviewed, { onSettled }),
    assessWithAi: () => assessing.mutate(),
    discard: () => {
      setDraft(null);
      setRestored(false);
      setStale(false);
    },
    /** After a refused stale save: take the newer version, with what was changed here laid back over it. */
    reload: async () => {
      setStale(false);
      setRestored(false);
      const { data: fresh, isError } = await saved.refetch();
      if (isError || !fresh) {
        setStale(true);
        toast.error(candidatesWording.text("useScorecardEditor.theAssessmentCouldNotBeToast"));
        return;
      }
      const mine = latestDraft.current;
      setDraft(mine ? rebased(mine, fresh) : null);
    },
  };
}

export type ScorecardEditor = ReturnType<typeof useScorecardEditor>;

function payloadOf(
  scorecard: CandidateScorecard,
  from: ScorecardValues & { baseVersion: number | null },
  markReviewed: boolean,
  keep: string[],
): SaveScorecardPayload {
  return {
    version: from.baseVersion,
    markReviewed,
    report: from.report,
    scores: scorecard.panels.flatMap((panel) =>
      panel.criteria.map((criterion) => {
        const entry = from.scores[criterionKey(criterion.panel, criterion.name)];
        return {
          panel: criterion.panel,
          name: criterion.name,
          score: entry?.score ?? null,
          evidence: entry?.evidence.trim() ? entry.evidence : null,
        };
      }),
    ),
    ...(keep.length > 0 && { keep }),
  };
}

/**
 * The values a review saves: each change or clear laid over the draft, and each keep named. A change that ends where
 * the AI had it is a keep, since a save that leaves a draft as it stands does not decide it.
 */
function decided(
  scorecard: CandidateScorecard,
  from: ScorecardDraft,
  decisions: Record<string, DraftDecision>,
): { values: ScorecardDraft; keep: string[] } {
  const criteria = scorecard.panels.flatMap((panel) => panel.criteria);
  const scores = { ...from.scores };
  const report = { ...from.report };
  const keep: string[] = [];
  for (const [key, decision] of Object.entries(decisions)) {
    if (isReportDraftKey(key)) {
      const section = key.slice("report:".length) as ReportSection;
      const text = decision.kind === "clear" ? "" : decision.kind === "rewrite" ? decision.text : null;
      if (text === null || text === (scorecard.report[section] ?? "")) keep.push(key);
      else report[section] = text;
      continue;
    }
    const criterion = criteria.find((each) => each.key === key);
    const entry: CriterionDraft | null =
      decision.kind === "clear"
        ? { score: null, evidence: "" }
        : decision.kind === "rescore"
          ? { score: decision.score, evidence: decision.evidence }
          : null;
    if (!criterion || !entry || (entry.score === criterion.score && entry.evidence === (criterion.evidence ?? ""))) {
      keep.push(key);
    } else {
      scores[criterionKey(criterion.panel, criterion.name)] = entry;
    }
  }
  return { values: { ...from, scores, report }, keep };
}

function holdsDrafts(scorecard: CandidateScorecard): boolean {
  return (
    scorecard.reportAiDrafted.length > 0 ||
    [...scorecard.panels.flatMap((panel) => panel.criteria), ...scorecard.retired].some(
      (criterion) => criterion.aiDrafted,
    )
  );
}

function valuesOf(scorecard: CandidateScorecard): ScorecardValues {
  const scores: Record<string, CriterionDraft> = {};
  for (const panel of scorecard.panels) {
    for (const criterion of panel.criteria) {
      scores[criterionKey(criterion.panel, criterion.name)] = {
        score: criterion.score,
        evidence: criterion.evidence ?? "",
      };
    }
  }
  return { scores, report: { ...scorecard.report } };
}

function draftOf(scorecard: CandidateScorecard): ScorecardDraft {
  const values = valuesOf(scorecard);
  return { ...values, baseVersion: scorecard.version, base: values };
}

/** The newer version with this tab's own changes on top: a change is what differs from the read it started from. */
function rebased(mine: ScorecardDraft, fresh: CandidateScorecard): ScorecardDraft | null {
  const next = draftOf(fresh);
  let changed = false;
  for (const [key, entry] of Object.entries(mine.scores)) {
    const was = mine.base.scores[key];
    if ((was && was.score === entry.score && was.evidence === entry.evidence) || !(key in next.scores)) continue;
    next.scores = { ...next.scores, [key]: entry };
    changed = true;
  }
  for (const section of REPORT_SECTIONS) {
    const text = mine.report[section];
    if ((mine.base.report[section] ?? "") === (text ?? "")) continue;
    next.report = { ...next.report, [section]: text };
    changed = true;
  }
  return changed ? next : null;
}

/** A draft kept before `base` was recorded cannot tell its changes from what it was handed, so it is let go. */
function readStoredDraft(candidateId: string): ScorecardDraft | null {
  try {
    const stored = sessionStorage.getItem(scorecardDraftKey(candidateId));
    const parsed = stored ? (JSON.parse(stored) as Partial<ScorecardDraft>) : null;
    return parsed?.base ? (parsed as ScorecardDraft) : null;
  } catch {
    return null;
  }
}

function storeDraft(candidateId: string, draft: ScorecardDraft | null) {
  try {
    if (draft) sessionStorage.setItem(scorecardDraftKey(candidateId), JSON.stringify(draft));
    else sessionStorage.removeItem(scorecardDraftKey(candidateId));
  } catch {
    // Storage refused (a private window): the draft lives as long as the drawer, as it would have anyway.
  }
}
