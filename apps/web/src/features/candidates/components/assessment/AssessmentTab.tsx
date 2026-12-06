import { useState, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, LinesSkeleton, TextArea } from "../../../../components/ui";
import { SegmentedControl } from "../../../../components/ui/SegmentedControl";
import { cn } from "../../../../lib/cn";
import { messageFor } from "../../../../lib/errorCodes";
import { formatShortDate } from "../../../../lib/datetime";
import { formatInstantDate } from "../../../../lib/format";
import { ConfidentialReportCard } from "../../../confidentialreports/components/ConfidentialReportCard";
import { useAiControls } from "../../../workspace/lib/useAiControls";
import { useWorkspaceVocabulary } from "../../../workspace/lib/vocabulary";
import { AiActionButton } from "../AiActionButton";
import type { CandidateCompensation } from "../../api/types";
import type { AssessmentAiDecision, CandidateScorecard, ScorecardCriterion } from "../../api/scorecardTypes";
import { criterionKey, type LivePanel } from "../../lib/scorecardScoring";
import {
  isReportDraftKey,
  reportDraftKey,
  type ReportSection,
  type ScorecardEditor,
} from "../../lib/useScorecardEditor";
import { AssessmentReviewDialog } from "./AssessmentReviewDialog";
import { PANEL_LOOK, reportSectionsOf } from "./assessmentVocabulary";
import { ScoreStepper } from "./ScoreStepper";
import { SourceList } from "./SourceList";
import { candidatesWording } from "../../wording";

type AssessmentView = "scores" | "report";

const VIEWS = [
  { value: "scores", label: "Competency scores" },
  { value: "report", label: "Assessment report" },
] as const;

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
 * under the scores. Saved from the footer — Save draft, or Submit assessment. Assess with AI drafts whatever
 * nobody has written, never a consultant's own value, and every AI draft is a person's to keep, change or clear in
 * the review dialog before it can be submitted (#1469); the AI decisions log under both views says who decided what.
 * Staff-only: it ranks a person.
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
  const { saved, tally } = editor;
  const isDraftingOff = useAiControls()?.draftAssessments === false;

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
        <p className="text-body font-semibold text-u-text">Nothing to score against yet</p>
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
      {editor.pendingDrafts.length > 0 && <ReviewBanner editor={editor} />}
      {editor.reviewOpen && <AssessmentReviewDialog editor={editor} candidateName={report?.candidateName} />}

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
            disabled={editor.isDirty || editor.isSaving || editor.aiDrafting !== "open"}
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
              {candidatesWording.text("assessmentTab.scoresOutOfTenCriteriaScored", {
                scoredCount: tally.scoredCount,
                criteriaCount: tally.criteriaCount,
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
  const state = criterionStateOf(editor, criterion.key, key, score);
  const tag = tagOf(state);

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
          {tag && <RowTag tag={tag} />}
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
          isAiDraft={state.kind === "draft"}
          onChange={(next) => editor.setScore(key, next)}
        />
        <span className="flex w-14 flex-none flex-col items-end">
          <span className={cn("font-mono text-note font-semibold", score === null ? "text-u-text3" : look.text)}>
            {score === null ? "—" : criterion.points}
          </span>
          <span className="font-mono text-eyebrow text-u-text3">/{criterion.maxPoints}</span>
        </span>
      </div>
      {lacksEvidence && <InsufficientEvidence verb="score" />}
      {open && (
        <div id={bodyId} className="flex flex-col gap-2 border-t border-u-border bg-u-sunken px-3 py-3">
          {criterion.description && (
            <p className="text-note text-u-text2">
              <span className="font-semibold text-u-text3">Brief criterion: </span>
              {criterion.description}
            </p>
          )}
          <SourceList sources={editor.sourcesOf(key)} />
          {state.kind === "decided" && <DecidedLine decision={state.decision} />}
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

/** The review's way in: how many AI drafts wait for a person, of what kind, and the button that opens them. */
function ReviewBanner({ editor }: { editor: ScorecardEditor }) {
  const pending = editor.pendingDrafts.length;
  const sections = editor.pendingDrafts.filter(isReportDraftKey).length;
  const scores = pending - sections;
  const parts = [
    scores > 0 && `${scores} ${scores === 1 ? "score" : "scores"}`,
    sections > 0 && `${sections} report ${sections === 1 ? "section" : "sections"}`,
  ].filter(Boolean);
  return (
    <div className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-2 rounded-u-control bg-u-inferred-tint px-3 py-2.5">
      <Icon d={ICONS.sparkle} size={14} className="flex-none text-u-inferred" />
      <span className="min-w-0 flex-1">
        <span className="block text-note font-semibold text-u-text">
          {pending} AI {pending === 1 ? "draft needs" : "drafts need"} your decision
        </span>
        <span className="block text-meta text-u-text2">
          {parts.join(" · ")} · none counts until you keep, change or clear it
        </span>
      </span>
      <Button size="xs" disabled={editor.isBusy} onClick={editor.openReview}>
        Review drafts
      </Button>
    </div>
  );
}

function InsufficientEvidence({ verb }: { verb: "score" | "draft" }) {
  return (
    <p className="ps-8 pe-3 pb-2.5 text-meta text-u-text3">
      {verb === "score"
        ? candidatesWording.text("assessmentTab.insufficientEvidenceToScore")
        : candidatesWording.text("assessmentTab.insufficientEvidenceToDraft")}
    </p>
  );
}

function DecidedLine({ decision }: { decision: AssessmentAiDecision }) {
  return (
    <p className="text-meta text-u-text3">
      {DECIDED_AS[decision.outcome]} by {decision.decidedByName ?? "Someone"} · {formatInstantDate(decision.decidedAt)}
    </p>
  );
}

/** Where one AI-draftable score or section stands: still the AI's, changed here and unsaved, or decided. */
type DraftState =
  | { kind: "draft" }
  | { kind: "changedHere"; cleared: boolean }
  | { kind: "scoredHere" }
  | { kind: "decided"; decision: AssessmentAiDecision }
  | { kind: "none" };

type RowTagLook = { text: string; tone: "ai" | "quiet" };

const DECIDED_AS: Record<AssessmentAiDecision["outcome"], string> = {
  kept: "Kept",
  changed: "Edited",
  cleared: "Cleared",
  scored: "Scored",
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

/** The tag beside a name: an AI draft waiting for the review, or a change here the next save decides. */
function tagOf(state: DraftState): RowTagLook | null {
  switch (state.kind) {
    case "draft":
      return { text: "AI draft", tone: "ai" };
    case "changedHere":
      return { text: `${state.cleared ? "Cleared" : "Edited"} · not saved`, tone: "quiet" };
    case "scoredHere":
      return { text: "Scored · not saved", tone: "quiet" };
    default:
      return null;
  }
}

function RowTag({ tag }: { tag: RowTagLook }) {
  return (
    <span
      className={cn(
        "flex-none rounded-sm px-1.5 py-px text-eyebrow font-medium whitespace-nowrap",
        tag.tone === "ai" ? "bg-u-inferred-tint text-u-inferred" : "bg-u-raised text-u-text3",
      )}
    >
      {tag.text}
    </span>
  );
}

/** Scores against criteria the brief has since dropped. One still holding an AI draft is kept in the review. */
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
                  <span className="flex items-center gap-1.5">
                    <span className="text-u-text2">{criterion.name}</span>
                    {criterion.aiDrafted && <RowTag tag={{ text: "AI draft", tone: "ai" }} />}
                  </span>
                  {criterion.evidence && (
                    <span className="mt-0.5 block text-meta text-u-text3">{criterion.evidence}</span>
                  )}
                </span>
                <span className="flex-none font-mono text-u-text3">{criterion.score ?? "—"}/10</span>
              </div>
              <RetiredDecision criterion={criterion} editor={editor} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function RetiredDecision({ criterion, editor }: { criterion: ScorecardCriterion; editor: ScorecardEditor }) {
  const decision = criterion.aiDrafted ? undefined : editor.decisionOf(criterion.key);
  if (!decision) return null;
  return (
    <div className="ps-6 pe-3 pb-2">
      <DecidedLine decision={decision} />
    </div>
  );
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
        const state = sectionStateOf(editor, section.id);
        const tag = tagOf(state);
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
              {tag ? (
                <RowTag tag={tag} />
              ) : (
                <span
                  className={cn(
                    "flex-none rounded-sm px-1.5 py-px font-mono text-eyebrow",
                    text.trim() ? "bg-u-raised text-u-text2" : "bg-u-signal-tint text-u-signal",
                  )}
                >
                  {text.trim() ? "Draft" : "Needs input"}
                </span>
              )}
            </button>
            {editor.reportLacksEvidence(section.id) && <InsufficientEvidence verb="draft" />}
            {isOpen && (
              <div id={bodyId} className="flex flex-col gap-2 px-3 pb-3">
                <SourceList sources={editor.reportSourcesOf(section.id)} />
                {state.kind === "decided" && <DecidedLine decision={state.decision} />}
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
              {candidatesWording.text("assessmentTab.noAiDraftKeptChanged")}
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
  if (editor.aiDrafting === "nothing_left") {
    return candidatesWording.text("assessmentTab.everyScoreAndSectionIs");
  }
  if (editor.aiDrafting === "nothing_new") {
    return candidatesWording.text("assessmentTab.nothingNewSinceTheAi", {
      draftedAt: formatInstantDate(aiDraftedAt),
    });
  }
  return aiDraftedAt
    ? candidatesWording.text("assessmentTab.aiDraftedItNeverChanges", { draftedAt: formatInstantDate(aiDraftedAt) })
    : candidatesWording.text("assessmentTab.theAiDraftsTechnicalScores");
}
