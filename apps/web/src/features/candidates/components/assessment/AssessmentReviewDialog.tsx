import { useRef, useState, type KeyboardEvent } from "react";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, TextArea } from "../../../../components/ui";
import { Modal } from "../../../../components/ui/Modal";
import { cn } from "../../../../lib/cn";
import { useWorkspaceVocabulary } from "../../../workspace/lib/vocabulary";
import type { CandidateScorecard, EvidenceSource, ScorecardCriterion } from "../../api/scorecardTypes";
import { criterionKey, tallyOf } from "../../lib/scorecardScoring";
import {
  reportDraftKey,
  type DraftDecision,
  type ReportSection,
  type ScorecardEditor,
} from "../../lib/useScorecardEditor";
import { PANEL_LOOK, reportSectionsOf } from "./assessmentVocabulary";
import { ScoreStepper } from "./ScoreStepper";
import { SourceList } from "./SourceList";
import { candidatesWording } from "../../wording";

const MAX_EVIDENCE = 2000;
const MAX_SECTION = 4000;
/** Where Change starts a criterion the AI left without a score. */
const CHANGE_FROM = 5;

type ReviewGroup = "technical" | "behavioural" | "report" | "retired";

const GROUP_TITLE: Record<ReviewGroup, string> = {
  technical: "Technical",
  behavioural: "Behavioural",
  report: "Assessment report",
  retired: "No longer in the brief",
};

type ReviewItem =
  | { key: string; group: ReviewGroup; kind: "criterion"; name: string; criterion: ScorecardCriterion }
  | { key: string; group: "report"; kind: "section"; name: string; section: ReportSection; text: string;
      sources: readonly EvidenceSource[] };

/**
 * Review AI drafts: every draft still waiting for a person on one list, grouped as the tab draws them, each kept,
 * changed or cleared — by button or by K, C and X — and all of it written by one save, which may also submit once
 * every draft is decided. Nothing is written before, and closing it decides nothing (#1469).
 */
export function AssessmentReviewDialog({
  editor,
  candidateName,
}: {
  editor: ScorecardEditor;
  candidateName?: string;
}) {
  const sections = reportSectionsOf(useWorkspaceVocabulary());
  const [decisions, setDecisions] = useState<Record<string, DraftDecision>>({});
  const rows = useRef(new Map<string, HTMLLIElement>());
  const firstRow = useRef<HTMLLIElement | null>(null);
  const scorecard = editor.saved.data;
  if (!scorecard) return null;

  const items = reviewItemsOf(scorecard, editor.pendingDrafts, sections);
  const inForce = Object.fromEntries(
    items.flatMap((item) => (decisions[item.key] ? [[item.key, decisions[item.key]] as const] : [])),
  );
  const decidedCount = Object.keys(inForce).length;
  const total = items.length;
  const allDecided = total > 0 && decidedCount === total;
  const pending = editor.isReviewing;
  const after = tallyOf(scorecard.panels, (key) => scoreAfter(scorecard, inForce, key, editor.scoreOf));

  const focusRow = (key: string | undefined) => {
    if (key) rows.current.get(key)?.focus();
  };
  const nextUndecided = (from: string, held: Record<string, DraftDecision>) => {
    const at = items.findIndex((item) => item.key === from);
    const rotated = [...items.slice(at + 1), ...items.slice(0, at)];
    return rotated.find((item) => !held[item.key])?.key;
  };
  const decide = (item: ReviewItem, decision: DraftDecision | null, advance: boolean) => {
    const next = { ...decisions };
    if (decision) next[item.key] = decision;
    else delete next[item.key];
    setDecisions(next);
    if (advance && decision) focusRow(nextUndecided(item.key, next));
  };
  const startChange = (item: ReviewItem) => {
    decide(item, changeOf(item), false);
    requestAnimationFrame(() => rows.current.get(item.key)?.querySelector("textarea")?.focus());
  };
  const handleKeyDown = (event: KeyboardEvent<HTMLLIElement>, item: ReviewItem, index: number) => {
    if (event.metaKey || event.ctrlKey || event.altKey || pending) return;
    if ((event.target as HTMLElement).closest("textarea, input")) return;
    const isRetired = item.group === "retired";
    const key = event.key.toLowerCase();
    if (key === "k") decide(item, { kind: "keep" }, true);
    else if (key === "c" && !isRetired) startChange(item);
    else if (key === "x" && !isRetired) decide(item, { kind: "clear" }, true);
    else if (key === "arrowdown") focusRow(items[index + 1]?.key);
    else if (key === "arrowup") focusRow(items[index - 1]?.key);
    else return;
    event.preventDefault();
  };
  const save = (markReviewed: boolean) => editor.review(inForce, markReviewed);

  const subtitle = total === 1
    ? `${candidateName ? `${candidateName} · ` : ""}${total} AI draft to review`
    : `${candidateName ? `${candidateName} · ` : ""}${total} AI drafts to review`;

  return (
    <Modal
      open
      onClose={editor.closeReview}
      dismissible={!pending}
      title="Review AI drafts"
      subtitle={subtitle}
      closeButton
      initialFocusRef={firstRow}
      className="md:w-[760px]"
      footer={
        <div className="flex w-full flex-wrap items-center justify-end gap-2">
          <span className="me-auto hidden text-meta text-u-text3 sm:inline">
            {candidatesWording.text("assessmentReviewDialog.nothingIsSavedUntilYou")}
          </span>
          <Button variant="secondary" disabled={pending} onClick={editor.closeReview}>
            Not now
          </Button>
          {allDecided ? (
            <>
              <Button
                variant="secondary"
                loading={pending && !editor.reviewingSubmit}
                disabled={pending}
                onClick={() => save(false)}
              >
                Save decisions
              </Button>
              <Button loading={editor.reviewingSubmit} disabled={pending} onClick={() => save(true)}>
                Save & submit
              </Button>
            </>
          ) : (
            <Button loading={pending} disabled={decidedCount === 0} onClick={() => save(false)}>
              {decidedCount === 0
                ? "Save decisions"
                : `Save ${decidedCount} ${decidedCount === 1 ? "decision" : "decisions"}`}
            </Button>
          )}
        </div>
      }
    >
      <div className="flex flex-col gap-3 pb-1">
        {editor.stale && (
          <div
            role="alert"
            className="flex items-center gap-2 rounded-u-control bg-u-offlimits-tint px-3 py-2 text-note text-u-offlimits"
          >
            <span className="flex-1">
              {candidatesWording.text("assessmentReviewDialog.someoneSavedThisAssessmentAfter")}
            </span>
            <button
              type="button"
              onClick={() => void editor.reload()}
              className="flex-none font-semibold underline-offset-2 hover:underline"
            >
              Reload
            </button>
          </div>
        )}
        <div>
          <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
            <p className="text-note text-u-text2">
              <span className="font-semibold text-u-text">
                {decidedCount} of {total} decided
              </span>{" "}
              · keep, change or clear each one
            </p>
            <span aria-hidden="true" className="hidden text-meta text-u-text3 md:inline">
              <Kbd>K</Kbd> keep · <Kbd>C</Kbd> change · <Kbd>X</Kbd> clear · <Kbd>↑</Kbd>
              <Kbd>↓</Kbd> move
            </span>
          </div>
          <div
            role="progressbar"
            aria-label="AI drafts decided"
            aria-valuemin={0}
            aria-valuemax={total}
            aria-valuenow={decidedCount}
            className="mt-2 h-1 overflow-hidden rounded-full bg-u-raised"
          >
            <div
              className="h-full rounded-full bg-u-accent transition-[width]"
              style={{ width: `${total === 0 ? 0 : (100 * decidedCount) / total}%` }}
            />
          </div>
        </div>
        {editor.isDirty && (
          <p className="text-meta text-u-text3">
            {candidatesWording.text("assessmentReviewDialog.yourOtherUnsavedChangesTo")}
          </p>
        )}

        {(["technical", "behavioural", "report", "retired"] as const).map((group) => {
          const inGroup = items.filter((item) => item.group === group);
          if (inGroup.length === 0) return null;
          return (
            <section key={group} aria-label={GROUP_TITLE[group]}>
              <h3 className="type-micro-label flex items-center gap-2 pb-1 font-mono text-u-text3">
                {group === "technical" || group === "behavioural" ? (
                  <span aria-hidden="true" className={cn("size-1.5 rounded-full", PANEL_LOOK[group].dot)} />
                ) : null}
                {GROUP_TITLE[group]}
                {group === "retired" && <span className="normal-case">· kept on file, not counted</span>}
              </h3>
              <ul>
                {inGroup.map((item) => {
                  const index = items.indexOf(item);
                  return (
                    <ReviewRow
                      key={item.key}
                      item={item}
                      decision={inForce[item.key] ?? null}
                      disabled={pending}
                      rowRef={(row) => {
                        if (row) rows.current.set(item.key, row);
                        else rows.current.delete(item.key);
                        if (index === 0) firstRow.current = row;
                      }}
                      onKeyDown={(event) => handleKeyDown(event, item, index)}
                      onDecide={(decision, advance) => decide(item, decision, advance)}
                      onStartChange={() => startChange(item)}
                    />
                  );
                })}
              </ul>
            </section>
          );
        })}
        {total === 0 && <p className="py-4 text-note text-u-text2">
          {candidatesWording.text("assessmentReviewDialog.everyAiDraftHasBeen")}
        </p>}

        <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1 border-t border-u-border pt-3 text-note">
          <span className="type-micro-label font-mono text-u-text3">After save</span>
          <span>
            <span className="font-semibold text-u-text">{after.overall}</span>
            <span className="text-u-text3"> / 100 overall</span>
          </span>
          {after.panels
            .filter((panel) => panel.criteria.length > 0)
            .map((panel) => (
              <span key={panel.panel} className={PANEL_LOOK[panel.panel].text}>
                {PANEL_LOOK[panel.panel].label} {panel.points}/{panel.share}
              </span>
            ))}
        </div>
      </div>
    </Modal>
  );
}

function ReviewRow({
  item,
  decision,
  disabled,
  rowRef,
  onKeyDown,
  onDecide,
  onStartChange,
}: {
  item: ReviewItem;
  decision: DraftDecision | null;
  disabled: boolean;
  rowRef: (row: HTMLLIElement | null) => void;
  onKeyDown: (event: KeyboardEvent<HTMLLIElement>) => void;
  onDecide: (decision: DraftDecision | null, advance: boolean) => void;
  onStartChange: () => void;
}) {
  const isRetired = item.group === "retired";
  const kind = decision?.kind ?? null;
  const isChanging = kind === "rescore" || kind === "rewrite";
  const toggle = (next: DraftDecision) => onDecide(kind === next.kind ? null : next, true);
  const isZeroWithSources =
    item.kind === "criterion" &&
    item.criterion.score === 0 &&
    item.criterion.sources.length > 0 &&
    (kind === null || kind === "keep");

  return (
    <li
      ref={rowRef}
      tabIndex={-1}
      onKeyDown={onKeyDown}
      className="-mx-2 rounded-u-control border-t border-u-border px-2 py-3.5 outline-none first:border-t-0 focus:bg-u-raised"
    >
      <div className="flex items-start gap-3">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-baseline gap-x-2">
            <span className="text-body font-semibold text-u-text">{item.name}</span>
            {item.kind === "criterion" && !isRetired && (
              <span className="font-mono text-meta text-u-text3">
                {candidatesWording.text("assessmentReviewDialog.inGroupUpToPts", {
                  weightInPanel: item.criterion.weightInPanel,
                  maxPoints: item.criterion.maxPoints,
                })}
              </span>
            )}
          </div>
          {item.kind === "criterion" ? (
            item.criterion.evidence && <p className="mt-1 text-note text-u-text2">{item.criterion.evidence}</p>
          ) : (
            <p className="mt-1 line-clamp-4 text-note whitespace-pre-line text-u-text2">{item.text}</p>
          )}
        </div>
        {item.kind === "criterion" && (
          <span
            className={cn(
              "flex-none rounded-sm px-1.5 py-0.5 font-mono text-note font-semibold",
              kind === "clear" || isChanging ? "bg-u-raised text-u-text3 line-through" : "bg-u-inferred-tint text-u-inferred",
            )}
          >
            <span className="sr-only">AI score </span>
            {item.criterion.score ?? "—"}/10
          </span>
        )}
      </div>
      <div className="mt-2">
        <SourceList sources={item.kind === "criterion" ? item.criterion.sources : item.sources} />
      </div>
      {isZeroWithSources && (
        <p className="mt-2 flex items-start gap-1.5 rounded-u-control bg-u-signal-tint px-2.5 py-1.5 text-meta text-u-signal">
          <Icon d={ICONS.warning} size={12} className="mt-0.5 flex-none" />
          {candidatesWording.text("assessmentReviewDialog.scoredWhileCitingSourcesA")}
        </p>
      )}

      <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
        <DecisionButton
          label="Keep"
          hint="K"
          name={item.name}
          pressed={kind === "keep"}
          disabled={disabled}
          tone="keep"
          onClick={() => toggle({ kind: "keep" })}
        />
        {!isRetired && (
          <>
            <DecisionButton
              label="Change"
              hint="C"
              name={item.name}
              pressed={isChanging}
              disabled={disabled}
              tone="change"
              onClick={() => (isChanging ? onDecide(null, false) : onStartChange())}
            />
            <DecisionButton
              label="Clear"
              hint="X"
              name={item.name}
              pressed={kind === "clear"}
              disabled={disabled}
              tone="clear"
              onClick={() => toggle({ kind: "clear" })}
            />
          </>
        )}
        {kind === "clear" && (
          <span className="text-meta text-u-text3">
            {item.kind === "criterion"
              ? candidatesWording.text("assessmentReviewDialog.leftUnscoredAnOpenQuestion")
              : candidatesWording.text("assessmentReviewDialog.leftEmptyForYouTo")}
          </span>
        )}
      </div>

      {decision?.kind === "rescore" && (
        <div className="mt-2.5 flex flex-col gap-2 rounded-u-control border border-u-border bg-u-sunken p-2.5">
          <div className="flex items-center gap-2">
            <span className="text-meta text-u-text3">Your score</span>
            <ScoreStepper
              name={item.name}
              score={decision.score}
              firstScore={CHANGE_FROM}
              isLocked={disabled}
              onChange={(score) => onDecide({ ...decision, score: score ?? 0 }, false)}
            />
          </div>
          <TextArea
            aria-label={`Your rationale for ${item.name}`}
            rows={3}
            value={decision.evidence}
            disabled={disabled}
            maxLength={MAX_EVIDENCE}
            onChange={(event) => onDecide({ ...decision, evidence: event.target.value }, false)}
            placeholder="What you saw that earns this score — a role, a result, what a referee said…"
            className="text-note"
          />
        </div>
      )}
      {decision?.kind === "rewrite" && (
        <div className="mt-2.5">
          <TextArea
            aria-label={`Your words for ${item.name}`}
            rows={5}
            value={decision.text}
            disabled={disabled}
            maxLength={MAX_SECTION}
            onChange={(event) => onDecide({ kind: "rewrite", text: event.target.value }, false)}
            className="text-note"
          />
        </div>
      )}
    </li>
  );
}

const DECISION_TONE = {
  keep: "border-u-direct bg-u-direct-tint text-u-direct",
  change: "border-u-accent bg-u-accent-tint text-u-accent",
  clear: "border-u-border-strong bg-u-raised text-u-text",
} as const;

function DecisionButton({
  label,
  hint,
  name,
  pressed,
  disabled,
  tone,
  onClick,
}: {
  label: string;
  hint: string;
  name: string;
  pressed: boolean;
  disabled: boolean;
  tone: keyof typeof DECISION_TONE;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      aria-label={`${label} ${name}`}
      disabled={disabled}
      onClick={onClick}
      className={cn(
        "inline-flex h-7 items-center gap-1.5 rounded-u-control border px-2.5 text-meta font-semibold transition",
        "disabled:opacity-50",
        pressed ? DECISION_TONE[tone] : "border-u-border-strong bg-u-surface text-u-text2 hover:text-u-text",
      )}
    >
      {pressed && <Icon d={ICONS.check} size={11} />}
      {label}
      <Kbd>{hint}</Kbd>
    </button>
  );
}

function Kbd({ children }: { children: string }) {
  return (
    <kbd
      aria-hidden="true"
      className="hidden rounded-sm border border-u-border px-1 font-mono text-eyebrow text-u-text3 md:inline"
    >
      {children}
    </kbd>
  );
}

function reviewItemsOf(
  scorecard: CandidateScorecard,
  pending: readonly string[],
  sections: ReturnType<typeof reportSectionsOf>,
): ReviewItem[] {
  const waiting = new Set(pending);
  const criteria: ReviewItem[] = scorecard.panels
    .flatMap((panel) => panel.criteria)
    .filter((criterion) => waiting.has(criterion.key))
    .map((criterion) => ({
      key: criterion.key,
      group: criterion.panel,
      kind: "criterion",
      name: criterion.name,
      criterion,
    }));
  const report: ReviewItem[] = sections
    .filter((section) => waiting.has(reportDraftKey(section.id)))
    .map((section) => ({
      key: reportDraftKey(section.id),
      group: "report",
      kind: "section",
      name: section.title,
      section: section.id,
      text: scorecard.report[section.id] ?? "",
      sources: scorecard.reportEvidence[section.id]?.sources ?? [],
    }));
  const retired: ReviewItem[] = scorecard.retired
    .filter((criterion) => waiting.has(criterion.key))
    .map((criterion) => ({ key: criterion.key, group: "retired", kind: "criterion", name: criterion.name, criterion }));
  return [
    ...criteria.filter((item) => item.group === "technical"),
    ...criteria.filter((item) => item.group === "behavioural"),
    ...report,
    ...retired,
  ];
}

function changeOf(item: ReviewItem): DraftDecision {
  return item.kind === "criterion"
    ? { kind: "rescore", score: item.criterion.score ?? CHANGE_FROM, evidence: item.criterion.evidence ?? "" }
    : { kind: "rewrite", text: item.text };
}

/** A criterion's score once the review saves: its decision where it has one, else what the tab holds. */
function scoreAfter(
  scorecard: CandidateScorecard,
  decisions: Record<string, DraftDecision>,
  key: string,
  scoreOf: (key: string) => number | null,
): number | null {
  const criterion = scorecard.panels
    .flatMap((panel) => panel.criteria)
    .find((each) => criterionKey(each.panel, each.name) === key);
  const decision = criterion ? decisions[criterion.key] : undefined;
  if (decision?.kind === "clear") return null;
  if (decision?.kind === "rescore") return decision.score;
  return scoreOf(key);
}
