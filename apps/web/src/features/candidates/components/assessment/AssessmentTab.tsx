import { useEffect, useState, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { LinesSkeleton, TextArea } from "../../../../components/ui";
import { SegmentedControl } from "../../../../components/ui/SegmentedControl";
import { cn } from "../../../../lib/cn";
import { messageFor } from "../../../../lib/errorCodes";
import { formatShortDate } from "../../../../lib/datetime";
import { formatInstantDate } from "../../../../lib/format";
import { ConfidentialReportCard } from "../../../confidentialreports/components/ConfidentialReportCard";
import { useAiControls } from "../../../workspace/lib/useAiControls";
import { useWorkspaceVocabulary, type WorkspaceVocabulary } from "../../../workspace/lib/vocabulary";
import { AiActionButton } from "../AiActionButton";
import type { CandidateCompensation } from "../../api/types";
import type {
  AssessmentAiDecision,
  CandidateScorecard,
  EvidenceSource,
  ScorecardCriterion,
  ScorecardPanel,
} from "../../api/scorecardTypes";
import { criterionKey, type LivePanel } from "../../lib/scorecardScoring";
import {
  isReportDraftKey,
  reportDraftKey,
  type ReportSection,
  type ScorecardEditor,
} from "../../lib/useScorecardEditor";
import { candidatesWording } from "../../wording";

type AssessmentView = "scores" | "report";

const VIEWS = [
  { value: "scores", label: "Competency scores" },
  { value: "report", label: "Assessment report" },
] as const;

const PANEL_LOOK: Record<ScorecardPanel, { label: string; dot: string; text: string; tint: string }> = {
  technical: { label: "Technical", dot: "bg-u-inferred", text: "text-u-inferred", tint: "bg-u-inferred-tint" },
  behavioural: { label: "Behavioural", dot: "bg-u-signal", text: "text-u-signal", tint: "bg-u-signal-tint" },
};

const MAX_EVIDENCE = 2000;
const MAX_SECTION = 4000;
/** Where a first press of + lands: the middle of the scale, one step either way from a view. */
const FIRST_SCORE = 5;
/** Where it lands on a competency the AI found no evidence for: there is no view to step from. */
const FIRST_SCORE_WITHOUT_EVIDENCE = 1;
const AI_LINE_ID = "assessment-ai-line";
const AI_LOG_ID = "assessment-ai-log";

export interface AssessmentReportContext {
  candidateId: string;
  candidateName: string;
  positionTitle: string;
  compensation: CandidateCompensation | null;
  onOpenDocuments?: () => void;
}

/**
 * The drawer's Assessment tab (`Position.dc.html`, Assessment): the consultant's own scores against the brief's
 * competencies, totalled out of 100 as they move, a written report in five sections, and the confidential report card
 * under the scores. Saved from the footer — Save draft, or Mark reviewed & submit. Assess with AI drafts whatever
 * nobody has written, never a consultant's own value, and each AI draft is a person's to confirm, change or clear
 * before it can be submitted (#1469); the AI decisions log under both views says who decided what. Staff-only: it
 * ranks a person.
 */
export function AssessmentTab({
  projectId,
  editor,
  report,
}: {
  projectId: string;
  editor: ScorecardEditor;
  /** Absent draws no confidential report card. */
  report?: AssessmentReportContext;
}) {
  const [view, setView] = useState<AssessmentView>("scores");
  const { saved, tally, focusTarget } = editor;
  const isDraftingOff = useAiControls()?.draftAssessments === false;
  // Next to confirm opens the view its draft is on before the effect below focuses its Confirm.
  const [shownTarget, setShownTarget] = useState(focusTarget);
  if (focusTarget !== shownTarget) {
    setShownTarget(focusTarget);
    if (focusTarget) setView(isReportDraftKey(focusTarget.key) ? "report" : "scores");
  }
  useEffect(() => {
    if (!focusTarget) return;
    const confirm = document.getElementById(confirmIdOf(focusTarget.key));
    confirm?.scrollIntoView?.({ block: "center", behavior: "smooth" });
    confirm?.focus({ preventScroll: true });
  }, [focusTarget]);

  if (saved.isError) return <p className="py-4 text-note text-u-text3">{messageFor(saved.error)}</p>;
  if (saved.isPending || !tally) {
    return (
      <div className="py-4">
        <LinesSkeleton />
      </div>
    );
  }
  const scorecard = saved.data;

  if (tally.criteriaCount === 0 && scorecard.retired.length === 0) {
    return (
      <div className="flex flex-col items-start gap-2 py-6">
        <p className="text-body font-semibold text-u-text">
          {candidatesWording.text("assessmentTab.nothingToScoreAgainstYet")}
        </p>
        <p className="text-note text-u-text3">{candidatesWording.text("assessmentTab.theBriefHasNoCompetencies")}</p>
        <Link
          to={`/projects/${projectId}?step=assessment`}
          className="mt-1 inline-flex items-center gap-1 text-note font-semibold text-u-accent hover:underline"
        >
          Open the brief's criteria
          <Icon d={ICONS.arrowRight} size={12} />
        </Link>
      </div>
    );
  }

  const status = scorecard.status === "reviewed" && !editor.isDirty ? "reviewed" : "draft";

  return (
    <div className="pb-4">
      {editor.stale && (
        <Banner tone="danger">
          <span className="flex-1">{candidatesWording.text("assessmentTab.someoneSavedThisAssessmentAfter")}</span>
          <BannerButton onClick={() => void editor.reload()}>Reload, keeping mine</BannerButton>
        </Banner>
      )}
      {editor.restored && editor.isDirty && !editor.stale && (
        <Banner tone="info">
          <span className="flex-1">{candidatesWording.text("assessmentTab.yourUnsavedChangesFromEarlier")}</span>
          <BannerButton onClick={editor.discard}>Discard</BannerButton>
        </Banner>
      )}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-x-3 gap-y-1.5">
        <span id={AI_LINE_ID} className="text-meta text-u-text3">
          {isDraftingOff
            ? candidatesWording.text("assessmentTab.aiDraftedAssessmentsAreOff")
            : aiLineOf(editor, scorecard.aiDraftedAt)}
        </span>
        {!isDraftingOff && (
          <AiActionButton
            label="Assess with AI"
            isBusy={editor.isAssessing}
            disabled={editor.isDirty || editor.isSaving || !editor.hasOpen}
            describedBy={AI_LINE_ID}
            onClick={editor.assessWithAi}
          />
        )}
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-3 border-y border-u-border py-3.5">
        <div className="min-w-24 flex-1">
          <div className="type-micro-label font-mono text-u-text3">Overall score</div>
          <div className="mt-0.5 flex items-baseline gap-1.5">
            <span className="type-figure text-u-text">{tally.overall}</span>
            <span className="text-note text-u-text3">/ 100</span>
          </div>
        </div>
        {tally.panels
          .filter((panel) => panel.criteria.length > 0)
          .map((panel) => (
            <div key={panel.panel} className="border-s border-u-border ps-4">
              <div className={cn("type-micro-label font-mono", PANEL_LOOK[panel.panel].text)}>
                {PANEL_LOOK[panel.panel].label}
              </div>
              <div className="mt-0.5 flex items-baseline gap-1">
                <span className={cn("text-lead font-semibold", PANEL_LOOK[panel.panel].text)}>
                  {panel.points}
                </span>
                <span className="font-mono text-meta text-u-text3">/{panel.share}</span>
              </div>
            </div>
          ))}
        <StatusChip status={status} scorecard={scorecard} isDirty={editor.isDirty} />
      </div>

      {report && <ConfidentialReportCard projectId={projectId} scorecard={scorecard} {...report} />}

      <SegmentedControl label="Assessment view" options={VIEWS} value={view} onChange={setView} className="mt-3" />

      {view === "scores" ? (
        <>
          <div className="mt-3 flex items-center justify-between gap-3 border-y border-u-border py-2">
            <span className="text-meta text-u-text3">
              {candidatesWording.text("assessmentTab.scoresOutOfCriteriaScored", {
                scoredCount: tally.scoredCount ?? "",
                criteriaCount: tally.criteriaCount ?? "",
              })}
            </span>
            <span aria-hidden="true" className="flex gap-1">
              {tally.panels.flatMap((panel) =>
                panel.criteria.map((criterion) => (
                  <span
                    key={criterionKey(criterion.panel, criterion.name)}
                    className={cn(
                      "size-1.5 rounded-full",
                      criterion.score === null ? "bg-u-border-strong" : PANEL_LOOK[panel.panel].dot,
                    )}
                  />
                )),
              )}
            </span>
          </div>
          {tally.panels
            .filter((panel) => panel.criteria.length > 0)
            .map((panel) => (
              <PanelSection key={panel.panel} panel={panel} editor={editor} />
            ))}
          {scorecard.retired.length > 0 && <RetiredScores criteria={scorecard.retired} editor={editor} />}
          <div className="flex flex-wrap items-center justify-between gap-3 pt-4">
            <span className="text-note text-u-text2">
              {candidatesWording.text("assessmentTab.readyToCaptureYourWritten")}
            </span>
            <button
              type="button"
              onClick={() => setView("report")}
              className="inline-flex items-center gap-1.5 rounded-u-control border border-u-border-strong bg-u-surface px-3 py-1.5 text-note font-medium text-u-text hover:border-u-text3"
            >
              <Icon d={ICONS.pencil} size={12} />
              Write assessment report
            </button>
          </div>
        </>
      ) : (
        <ReportSections editor={editor} />
      )}
      <AiDecisionsLog editor={editor} scorecard={scorecard} />
      <p className="pt-1 text-meta text-u-text3">
        {candidatesWording.text("assessmentTab.yourTeamSeesThisAssessment")}
      </p>
    </div>
  );
}

function PanelSection({ panel, editor }: { panel: LivePanel; editor: ScorecardEditor }) {
  const look = PANEL_LOOK[panel.panel];
  return (
    <section aria-label={`${look.label} competencies`} className="border-b border-u-border py-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="flex items-center gap-2">
          <span aria-hidden="true" className={cn("size-2 rounded-full", look.dot)} />
          <span className={cn("type-micro-label font-mono", look.text)}>{look.label}</span>
          <span className={cn("rounded-sm px-1.5 py-px font-mono text-meta", look.tint, look.text)}>
            {panel.share}% of total
          </span>
        </span>
        <span className="flex items-baseline gap-1">
          <span className={cn("text-body font-semibold", look.text)}>
            {panel.average ?? "—"}
          </span>
          <span className="font-mono text-meta text-u-text3">
            /10 avg · {panel.points}/{panel.share} pts
          </span>
        </span>
      </div>
      <div className="mt-2.5 hidden items-center px-3 pb-1 sm:flex" aria-hidden="true">
        <span className="type-micro-label min-w-0 flex-1 font-mono text-u-text3">Criterion</span>
        <span className="type-micro-label w-14 flex-none text-center font-mono text-u-text3">Weight</span>
        <span className="type-micro-label w-28 flex-none text-center font-mono text-u-text3">Score</span>
        <span className="type-micro-label w-14 flex-none text-end font-mono text-u-text3">Points</span>
      </div>
      <div className="mt-1 flex flex-col gap-2">
        {panel.criteria.map((criterion) => (
          <CriterionRow key={criterionKey(criterion.panel, criterion.name)} criterion={criterion} editor={editor} />
        ))}
      </div>
    </section>
  );
}

function CriterionRow({
  criterion,
  editor,
}: {
  criterion: LivePanel["criteria"][number];
  editor: ScorecardEditor;
}) {
  const [open, setOpen] = useState(false);
  const key = criterionKey(criterion.panel, criterion.name);
  const { score } = criterion;
  const look = PANEL_LOOK[criterion.panel];
  const bodyId = `criterion-${key.replace(/[^a-z0-9]+/g, "-")}`;
  const evidence = editor.evidenceOf(key);
  const lacksEvidence = editor.lacksEvidence(key);

  return (
    <div className="overflow-hidden rounded-u-control border border-u-border bg-u-surface">
      <div className="flex flex-wrap items-center gap-y-2 px-3 py-2.5">
        <button
          type="button"
          aria-expanded={open}
          aria-controls={bodyId}
          onClick={() => setOpen((shown) => !shown)}
          className="flex min-w-0 flex-1 items-center gap-1.5 text-start"
        >
          <Icon
            d={ICONS.chevronRight}
            size={12}
            className={cn("flex-none text-u-text3 transition-transform", open && "rotate-90")}
          />
          <span className="truncate text-note font-semibold text-u-text">{criterion.name}</span>
          {evidence.trim() && (
            <Icon d={ICONS.fileText} size={11} className="flex-none text-u-text3" aria-label="Has evidence" />
          )}
        </button>
        <span className="flex w-14 flex-none flex-col items-center">
          <span className={cn("font-mono text-meta font-medium", look.text)}>{criterion.weightInPanel}%</span>
          <span className="text-eyebrow text-u-text3">in group</span>
        </span>
        <ScoreStepper
          name={criterion.name}
          score={score}
          firstScore={lacksEvidence ? FIRST_SCORE_WITHOUT_EVIDENCE : FIRST_SCORE}
          isLocked={editor.isAssessing}
          onChange={(next) => editor.setScore(key, next)}
        />
        <span className="flex w-14 flex-none flex-col items-end">
          <span className={cn("font-mono text-note font-semibold", score === null ? "text-u-text3" : look.text)}>
            {score === null ? "—" : criterion.points}
          </span>
          <span className="font-mono text-eyebrow text-u-text3">/{criterion.maxPoints}</span>
        </span>
      </div>
      <DraftStrip
        draftKey={criterion.key}
        label={criterion.name}
        state={criterionStateOf(editor, criterion.key, key, score)}
        lacksEvidence={lacksEvidence}
        sources={editor.sourcesOf(key)}
        verb="score"
        editor={editor}
      />
      {open && (
        <div id={bodyId} className="flex flex-col gap-2 border-t border-u-border bg-u-sunken px-3 py-3">
          {criterion.description && (
            <p className="text-note text-u-text2">
              <span className="font-semibold text-u-text3">Brief criterion: </span>
              {criterion.description}
            </p>
          )}
          <label className="flex flex-col gap-1">
            <span className="type-micro-label font-mono text-u-text3">Evidence / rationale</span>
            <TextArea
              rows={3}
              value={evidence}
              disabled={editor.isAssessing}
              maxLength={MAX_EVIDENCE}
              onChange={(event) => editor.setEvidence(key, event.target.value)}
              placeholder="What you saw that earns this score — a role, a result, what a referee said…"
              className="text-note"
            />
          </label>
          <div className="flex items-center justify-between gap-3">
            <span className="text-meta text-u-text3">
              {candidatesWording.text("assessmentTab.missingEvidenceIsAnOpen")}
            </span>
            {score !== null && (
              <button
                type="button"
                disabled={editor.isAssessing}
                onClick={() => editor.setScore(key, null)}
                className="flex-none text-meta font-medium text-u-text3 hover:text-u-text"
              >
                Clear score
              </button>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

/**
 * Where an AI-drafted score or section stands (#1469): AI draft with its own Confirm, or who confirmed, edited, cleared
 * or scored it and when; what it rests on, as chips; or, where the AI was not allowed to draft it, why — behaviour is
 * scored only from what a note or a call records.
 */
function DraftStrip({
  draftKey,
  label,
  state,
  lacksEvidence,
  sources,
  verb,
  editor,
}: {
  draftKey: string;
  label: string;
  state: DraftState;
  lacksEvidence: boolean;
  sources: readonly EvidenceSource[];
  verb: "score" | "draft";
  editor: ScorecardEditor;
}) {
  const badge = badgeOf(state);
  if (!badge && !lacksEvidence && sources.length === 0) return null;
  return (
    <div className="flex flex-col gap-1.5 ps-8 pe-3 pb-2.5">
      {(badge || lacksEvidence) && (
        <div className="flex min-h-6 items-center gap-2">
          {badge && (
            <span
              className={cn(
                "inline-flex flex-none items-center rounded-sm px-1.5 py-0.5 text-eyebrow font-medium whitespace-nowrap",
                BADGE_TONE[badge.tone],
              )}
            >
              {badge.text}
            </span>
          )}
          {lacksEvidence && (
            <p className="min-w-0 flex-1 text-meta text-u-text3">
              {verb === "score"
                ? candidatesWording.text("assessmentTab.insufficientEvidenceToScore")
                : candidatesWording.text("assessmentTab.insufficientEvidenceToDraft")}
            </p>
          )}
          {state.kind === "draft" && (
            <button
              type="button"
              id={confirmIdOf(draftKey)}
              aria-label={`Confirm the AI draft of ${label}`}
              disabled={editor.isBusy}
              onClick={() => editor.confirm(draftKey)}
              className="ms-auto inline-flex h-6 flex-none items-center gap-1 rounded-u-control border border-u-border-strong bg-u-surface px-2 text-meta font-semibold text-u-text hover:border-u-direct hover:text-u-direct disabled:opacity-50"
            >
              <Icon d={ICONS.check} size={11} />
              Confirm
            </button>
          )}
        </div>
      )}
      {sources.length > 0 && (
        <div className="flex flex-wrap items-center gap-x-1.5 gap-y-1">
          <span aria-hidden="true" className="text-eyebrow text-u-text3">
            Sources
          </span>
          <ul aria-label="Sources" className="contents">
            {sources.map((source, index) => (
              <li
                key={`${source.kind}-${source.refId ?? index}-${source.label}`}
                className="rounded-sm border border-u-border bg-u-raised px-1.5 py-px text-eyebrow whitespace-nowrap text-u-text2"
              >
                {chipOf(source)}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}

function chipOf(source: EvidenceSource): string {
  const day = source.at ? formatInstantDate(source.at) : null;
  return day ? `${source.label} · ${day}` : source.label;
}

/** Where one AI-draftable score or section stands, for its strip's badge and its Confirm. */
type DraftState =
  | { kind: "draft" }
  | { kind: "changedHere"; cleared: boolean }
  | { kind: "scoredHere" }
  | { kind: "decided"; decision: AssessmentAiDecision }
  | { kind: "none" };

type BadgeTone = "ai" | "kept" | "quiet";

const BADGE_TONE: Record<BadgeTone, string> = {
  ai: "bg-u-inferred-tint text-u-inferred",
  kept: "bg-u-direct-tint text-u-direct",
  quiet: "bg-u-raised text-u-text3",
};

const DECIDED_AS: Record<AssessmentAiDecision["outcome"], { verb: string; tone: BadgeTone }> = {
  kept: { verb: "Confirmed", tone: "kept" },
  changed: { verb: "Edited", tone: "kept" },
  cleared: { verb: "Cleared", tone: "quiet" },
  scored: { verb: "Scored", tone: "quiet" },
};

function criterionStateOf(editor: ScorecardEditor, draftKey: string, key: string, score: number | null): DraftState {
  if (editor.isAiDrafted(key)) return { kind: "draft" };
  if (editor.isAiDraftChanged(key)) {
    return { kind: "changedHere", cleared: score === null && !editor.evidenceOf(key).trim() };
  }
  if (editor.isScoredHere(key)) return { kind: "scoredHere" };
  return decidedStateOf(editor, draftKey);
}

function sectionStateOf(editor: ScorecardEditor, section: ReportSection): DraftState {
  if (editor.isReportAiDrafted(section)) return { kind: "draft" };
  if (editor.isReportAiDraftChanged(section)) {
    return { kind: "changedHere", cleared: !editor.reportOf(section).trim() };
  }
  return decidedStateOf(editor, reportDraftKey(section));
}

function decidedStateOf(editor: ScorecardEditor, draftKey: string): DraftState {
  const decision = editor.decisionOf(draftKey);
  return decision ? { kind: "decided", decision } : { kind: "none" };
}

function badgeOf(state: DraftState): { text: string; tone: BadgeTone } | null {
  switch (state.kind) {
    case "draft":
      return { text: "AI draft", tone: "ai" };
    case "changedHere":
      return { text: `${state.cleared ? "Cleared" : "Edited"} · not saved yet`, tone: "quiet" };
    case "scoredHere":
      return { text: "Scored · not saved yet", tone: "quiet" };
    case "decided": {
      const { verb, tone } = DECIDED_AS[state.decision.outcome];
      const who = state.decision.decidedByName ?? "Someone";
      return { text: `${verb} by ${who} · ${formatInstantDate(state.decision.decidedAt)}`, tone };
    }
    case "none":
      return null;
  }
}

/** The id Next to confirm focuses: one per draft key, safe in a selector. */
function confirmIdOf(draftKey: string): string {
  return `assess-confirm-${draftKey.toLowerCase().replace(/[^a-z0-9]+/g, "-")}`;
}

/** −, the score, +. Unscored reads "—"; the first + lands on `firstScore`, and Clear score takes it back to unscored. */
function ScoreStepper({
  name,
  score,
  firstScore,
  isLocked,
  onChange,
}: {
  name: string;
  score: number | null;
  firstScore: number;
  isLocked: boolean;
  onChange: (score: number | null) => void;
}) {
  const step = "grid h-7 w-7 place-items-center text-u-text3 hover:text-u-text disabled:opacity-35 disabled:hover:text-u-text3";
  return (
    <span className="flex w-28 flex-none justify-center">
      <span
        role="group"
        aria-label={`Score for ${name}`}
        className="flex h-7 items-center rounded-u-control border border-u-border bg-u-sunken"
      >
        <button
          type="button"
          aria-label={`Lower ${name}`}
          disabled={isLocked || score === null || score <= 0}
          onClick={() => score !== null && onChange(score - 1)}
          className={step}
        >
          <Icon d="M5 12h14" size={12} />
        </button>
        <output
          aria-live="polite"
          aria-label={`${name} score`}
          className="w-9 border-x border-u-border text-center font-mono text-note font-semibold text-u-text"
        >
          {score ?? "—"}
        </output>
        <button
          type="button"
          aria-label={`Raise ${name}`}
          disabled={isLocked || (score !== null && score >= 10)}
          onClick={() => onChange(score === null ? firstScore : score + 1)}
          className={step}
        >
          <Icon d={ICONS.plus} size={12} />
        </button>
      </span>
    </span>
  );
}

/** Scores against criteria the brief has since dropped. One still holding an AI draft is confirmed here too. */
function RetiredScores({ criteria, editor }: { criteria: readonly ScorecardCriterion[]; editor: ScorecardEditor }) {
  const [open, setOpen] = useState(() => criteria.some((criterion) => criterion.aiDrafted));
  return (
    <section aria-label="No longer in the brief" className="border-b border-u-border py-3">
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen((shown) => !shown)}
        className="flex w-full items-center gap-1.5 text-start text-note font-medium text-u-text3 hover:text-u-text2"
      >
        <Icon d={ICONS.chevronRight} size={12} className={cn("transition-transform", open && "rotate-90")} />
        No longer in the brief
        <span className="font-mono text-meta">{criteria.length}</span>
        <span className="ms-auto text-meta">Kept, not counted</span>
      </button>
      {open && (
        <ul className="mt-2 flex flex-col gap-1.5">
          {criteria.map((criterion) => (
            <li key={criterionKey(criterion.panel, criterion.name)} className="rounded-u-control bg-u-sunken text-note">
              <div className="flex items-start gap-2 px-3 py-2">
                <span className={cn("mt-1.5 size-1.5 flex-none rounded-full", PANEL_LOOK[criterion.panel].dot)} />
                <span className="min-w-0 flex-1">
                  <span className="text-u-text2">{criterion.name}</span>
                  {criterion.evidence && (
                    <span className="mt-0.5 block text-meta text-u-text3">{criterion.evidence}</span>
                  )}
                </span>
                <span className="flex-none font-mono text-u-text3">{criterion.score ?? "—"}/10</span>
              </div>
              <DraftStrip
                draftKey={criterion.key}
                label={criterion.name}
                state={criterion.aiDrafted ? { kind: "draft" } : decidedStateOf(editor, criterion.key)}
                lacksEvidence={false}
                sources={criterion.aiDrafted ? criterion.sources : []}
                verb="score"
                editor={editor}
              />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function reportSectionsOf(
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

function ReportSections({ editor }: { editor: ScorecardEditor }) {
  const sections = reportSectionsOf(useWorkspaceVocabulary());
  const [open, setOpen] = useState<ReportSection | null>(() =>
    sections.find((section) => !editor.reportOf(section.id).trim())?.id ?? null,
  );

  return (
    <div className="flex flex-col gap-2 pt-3">
      {sections.map((section) => {
        const text = editor.reportOf(section.id);
        const isOpen = open === section.id;
        const bodyId = `report-${section.id}`;
        return (
          <div key={section.id} className="overflow-hidden rounded-u-control border border-u-border bg-u-surface">
            <button
              type="button"
              aria-expanded={isOpen}
              aria-controls={bodyId}
              onClick={() => setOpen(isOpen ? null : section.id)}
              className="flex w-full items-center gap-2 px-3 py-3 text-start"
            >
              <Icon
                d={ICONS.chevronRight}
                size={12}
                className={cn("flex-none text-u-text3 transition-transform", isOpen && "rotate-90")}
              />
              <span className="min-w-0 flex-1">
                <span className="flex items-center gap-1 text-note font-semibold text-u-text">
                  {section.title}
                </span>
                {!isOpen && text.trim() && (
                  <span className="mt-0.5 block truncate text-meta text-u-text3">{text.trim()}</span>
                )}
              </span>
              <span
                className={cn(
                  "flex-none rounded-sm px-1.5 py-px font-mono text-eyebrow",
                  text.trim() ? "bg-u-raised text-u-text2" : "bg-u-signal-tint text-u-signal",
                )}
              >
                {text.trim() ? "Draft" : "Needs input"}
              </span>
            </button>
            <DraftStrip
              draftKey={reportDraftKey(section.id)}
              label={section.title}
              state={sectionStateOf(editor, section.id)}
              lacksEvidence={editor.reportLacksEvidence(section.id)}
              sources={editor.reportSourcesOf(section.id)}
              verb="draft"
              editor={editor}
            />
            {isOpen && (
              <div id={bodyId} className="px-3 pb-3">
                <TextArea
                  aria-label={section.title}
                  rows={5}
                  value={text}
                  disabled={editor.isAssessing}
                  maxLength={MAX_SECTION}
                  onChange={(event) => editor.setReport(section.id, event.target.value)}
                  placeholder={section.placeholder}
                  className="text-note"
                />
              </div>
            )}
          </div>
        );
      })}
      <p className="pt-2 text-meta text-u-text3">
        {candidatesWording.text("assessmentTab.missingEvidenceIsAnOpenQuestion")}
      </p>
    </div>
  );
}

const OUTCOME_LOOK: Record<Exclude<AssessmentAiDecision["outcome"], "scored">, { label: string; ink: string }> = {
  kept: { label: "Kept", ink: "text-u-direct" },
  changed: { label: "Changed", ink: "text-u-accent" },
  cleared: { label: "Cleared", ink: "text-u-text3" },
};

const SECTION_CHANGE: Record<Exclude<AssessmentAiDecision["outcome"], "scored">, string> = {
  kept: "AI draft → as drafted",
  changed: "AI draft → rewritten",
  cleared: "AI draft → removed",
};

/**
 * What the AI drafted against what the team decided, newest first (V265). Staff-only, like the whole tab. A criterion
 * a person scored where the AI found too little evidence is no AI draft, so it is badged on its row and not logged.
 */
function AiDecisionsLog({ editor, scorecard }: { editor: ScorecardEditor; scorecard: CandidateScorecard }) {
  const titles = reportSectionsOf(useWorkspaceVocabulary());
  const [open, setOpen] = useState(true);
  const lines = editor.decisions.filter(
    (decision): decision is AssessmentAiDecision & { outcome: keyof typeof OUTCOME_LOOK } =>
      decision.outcome !== "scored",
  );
  const stillDrafted = new Set([
    ...[...scorecard.panels.flatMap((panel) => panel.criteria), ...scorecard.retired]
      .filter((criterion) => criterion.aiDrafted)
      .map((criterion) => criterion.key),
    ...scorecard.reportAiDrafted.map(reportDraftKey),
  ]);
  const decided = new Set(lines.map((line) => line.key).filter((key) => !stillDrafted.has(key)));
  const drafted = new Set([...stillDrafted, ...decided]).size;
  if (drafted === 0 && !scorecard.aiDraftedAt) return null;

  return (
    <section aria-label="AI decisions" className="mt-3 flex flex-col gap-2 border-t border-u-border py-3">
      <button
        type="button"
        aria-expanded={open}
        aria-controls={AI_LOG_ID}
        onClick={() => setOpen((shown) => !shown)}
        className="flex items-center gap-1.5 self-start text-start"
      >
        <Icon
          d={ICONS.chevronRight}
          size={12}
          className={cn("flex-none text-u-text3 transition-transform", open && "rotate-90")}
        />
        <span className="text-note font-semibold text-u-text">AI decisions</span>
        <span className="text-meta text-u-text3">
          {decided.size} of {drafted} AI drafts decided
        </span>
      </button>
      {open && (
        <div id={AI_LOG_ID} role="list" className="flex flex-col ps-5">
          {lines.map((line) => (
            <div
              key={`${line.key}-${line.decidedAt}`}
              role="listitem"
              className="border-b border-u-border py-1.5 text-meta text-u-text2"
            >
              <span className="font-semibold text-u-text">
                {line.criterion ?? titles.find((section) => section.id === line.section)?.title ?? line.key}
              </span>
              {" · "}
              {line.section ? SECTION_CHANGE[line.outcome] : criterionChangeOf(line)}
              {" · "}
              <span className={cn("font-semibold", OUTCOME_LOOK[line.outcome].ink)}>
                {OUTCOME_LOOK[line.outcome].label}
              </span>
              {" · "}
              <span className="text-u-text3">
                {line.decidedByName ?? "Someone"} · {formatShortDate(line.decidedAt)}
              </span>
            </div>
          ))}
          {lines.length === 0 && (
            <span className="py-1.5 text-meta text-u-text3">
              {candidatesWording.text("assessmentTab.noAiDraftConfirmedChanged")}
            </span>
          )}
        </div>
      )}
      <span className="ps-5 text-eyebrow text-u-text3">
        {candidatesWording.text("assessmentTab.onlyYourTeamSeesThis")}
      </span>
    </section>
  );
}

function criterionChangeOf(line: AssessmentAiDecision): string {
  const ai = line.aiScore ?? "—";
  return line.outcome === "cleared" ? `AI ${ai} → cleared` : `AI ${ai} → ${line.finalScore ?? "—"}`;
}

function StatusChip({
  status,
  scorecard,
  isDirty,
}: {
  status: "draft" | "reviewed";
  scorecard: { reviewedAt: string | null; reviewedByName: string | null; updatedAt: string | null };
  isDirty: boolean;
}) {
  if (status === "reviewed") {
    return (
      <span className="flex flex-col items-end gap-0.5">
        <span className="inline-flex items-center gap-1 rounded-sm bg-u-direct-tint px-1.5 py-0.5 text-meta font-medium text-u-direct">
          <Icon d={ICONS.check} size={11} />
          Reviewed
        </span>
        <span className="font-mono text-eyebrow text-u-text3">
          {scorecard.reviewedByName ?? "Someone"} · {formatInstantDate(scorecard.reviewedAt)}
        </span>
      </span>
    );
  }
  return (
    <span className="flex flex-col items-end gap-0.5">
      <span className="rounded-sm bg-u-inferred-tint px-1.5 py-0.5 text-meta font-medium text-u-inferred">Draft</span>
      <span className="font-mono text-eyebrow text-u-text3">
        {isDirty ? "Unsaved changes" : scorecard.updatedAt ? `Saved ${formatInstantDate(scorecard.updatedAt)}` : "Not started"}
      </span>
    </span>
  );
}

function Banner({ tone, children }: { tone: "info" | "danger"; children: ReactNode }) {
  return (
    <div
      role={tone === "danger" ? "alert" : "status"}
      className={cn(
        "mt-3 flex items-center gap-2 rounded-u-control px-3 py-2 text-note",
        tone === "danger" ? "bg-u-offlimits-tint text-u-offlimits" : "bg-u-accent-tint text-u-accent",
      )}
    >
      {children}
    </div>
  );
}

function BannerButton({ onClick, children }: { onClick: () => void; children: ReactNode }) {
  return (
    <button type="button" onClick={onClick} className="flex-none font-semibold underline-offset-2 hover:underline">
      {children}
    </button>
  );
}

/** Says what the button will do — or, while it cannot, why — so the reason is read, not only hovered. */
function aiLineOf(editor: ScorecardEditor, aiDraftedAt: string | null): string {
  if (editor.isAssessing) return candidatesWording.text("assessmentTab.theAiIsReadingThe");
  if (editor.isDirty) return candidatesWording.text("assessmentTab.saveOrDiscardYourChanges");
  if (!editor.hasOpen) return candidatesWording.text("assessmentTab.everyScoreAndSectionIs");
  return aiDraftedAt
    ? candidatesWording.text("assessmentTab.aiDraftedItNeverChanges", { instantDate: formatInstantDate(aiDraftedAt) })
    : candidatesWording.text("assessmentTab.theAiDraftsTechnicalScores");
}
