import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Select } from "../../../components/ui";
import { CheckBox } from "../../../components/ui/FilterCheckRow";
import { cn } from "../../../lib/cn";
import { messageForCode } from "../../../lib/errorCodes";
import { findStatus } from "../../candidates/lib/pipelineStatus";
import { reasonsOfferedAt } from "../../candidates/lib/useExitReasonPrompt";
import * as pipelineApi from "../../workspace/api/pipelineApi";
import type { ExitReason } from "../../workspace/api/types";
import { usePipelineCatalog } from "../../workspace/lib/usePipelineCatalog";
import type { ChangesOutcome, ConfirmedChange, ProposedChange } from "../api/types";
import { assistantWording } from "../wording";

const CHANGE_STATUS = "candidates.change_status";
const MOVE_COMPANY = "companies.move_stage";

interface Choice {
  ticked: boolean;
  reasonId: string;
  note: string;
}

/**
 * `Assistant.dc.html`'s proposed changes: nothing changes until the consultant ticks and confirms, and each then runs
 * as them. A way out of the process takes its reason and note from the consultant, never from the model.
 */
export function AssistantChangesCard({
  changes,
  outcome,
  confirming,
  onConfirm,
}: {
  changes: ProposedChange[];
  outcome: ChangesOutcome | null;
  confirming: boolean;
  onConfirm: (changes: ConfirmedChange[]) => void;
}) {
  const { catalog, isLoaded: catalogLoaded } = usePipelineCatalog();
  const reasons = useQuery({
    queryKey: pipelineApi.EXIT_REASONS_KEY,
    queryFn: ({ signal }) => pipelineApi.exitReasons(signal),
    staleTime: 60_000,
  });
  const [choices, setChoices] = useState<Choice[]>(() =>
    changes.map(() => ({ ticked: true, reasonId: "", note: "" })),
  );

  const reasonsFor = (change: ProposedChange): ExitReason[] | null => {
    if (change.capability !== CHANGE_STATUS) return null;
    const found = findStatus(catalog, change.value);
    return found?.status.outOfProcess ? reasonsOfferedAt(reasons.data, found.status.id) : null;
  };
  const needsReason = (change: ProposedChange, index: number) => {
    const offered = reasonsFor(change);
    if (!offered || offered.length === 0 || !choices[index].ticked) return false;
    const chosen = offered.find((reason) => reason.id === choices[index].reasonId);
    return !chosen || (chosen.requiresNote && !choices[index].note.trim());
  };

  if (outcome) return <ChangesMade changes={changes} outcome={outcome} />;

  const ticked = choices.filter((choice) => choice.ticked).length;
  // Until the catalog and the reasons are in, a way out cannot be told from any other status, and a confirm
  // made then would be refused for want of a reason the card never asked for.
  const statusTicked = changes.some((change, index) => change.capability === CHANGE_STATUS && choices[index].ticked);
  const waitingForReasons = statusTicked && (!catalogLoaded || !reasons.isSuccess);
  const missingReason = !waitingForReasons && changes.some(needsReason);
  const blocked = ticked === 0 || waitingForReasons || missingReason || confirming;
  const caption =
    ticked === 0
      ? "Nothing selected"
      : waitingForReasons
        ? reasons.isError
          ? assistantWording.text("assistantChangesCard.theReasonsCouldNotBe")
          : assistantWording.text("assistantChangesCard.readingTheReasonsAWay")
        : missingReason
          ? assistantWording.text("assistantChangesCard.aWayOutNeedsIts")
          : ticked === 1
            ? assistantWording.text("assistantChangesCard.confirmChangeMadeAsYou", { ticked })
            : assistantWording.text("assistantChangesCard.confirmChangesMadeAsYou", { ticked });

  const update = (index: number, patch: Partial<Choice>) =>
    setChoices((current) => current.map((choice, at) => (at === index ? { ...choice, ...patch } : choice)));

  const handleConfirm = () => {
    if (blocked) return;
    onConfirm(
      changes.flatMap((change, index) => {
        const choice = choices[index];
        if (!choice.ticked) return [];
        const confirmed: ConfirmedChange = { index };
        if (reasonsFor(change) && choice.reasonId) confirmed.reasonId = choice.reasonId;
        if (reasonsFor(change) && choice.note.trim()) confirmed.note = choice.note.trim();
        return [confirmed];
      }),
    );
  };

  return (
    <section
      aria-label="Proposed changes"
      className="overflow-hidden rounded-u-card border border-u-accent bg-u-surface shadow-[var(--u-e3)]"
    >
      <div className="border-b border-u-border bg-u-inferred-tint px-3 py-2.5">
        <p className="font-sans text-note font-semibold text-u-text">Proposed changes</p>
        <p className="mt-0.5 font-mono text-meta text-u-text3">
          {assistantWording.text("assistantChangesCard.nothingHasChangedYet")}
        </p>
      </div>
      {changes.map((change, index) => {
        const choice = choices[index];
        const offered = reasonsFor(change);
        return (
          <div
            key={`${change.capability}-${change.targetId}`}
            className={cn("border-b border-u-border px-3 py-2.5", choice.ticked && "bg-u-inferred-tint")}
          >
            <button
              type="button"
              role="checkbox"
              aria-checked={choice.ticked}
              onClick={() => update(index, { ticked: !choice.ticked })}
              className="flex w-full items-start gap-2.5 text-start"
            >
              <span className="mt-0.5">
                <CheckBox checked={choice.ticked} />
              </span>
              <span className={cn("min-w-0 flex-1", !choice.ticked && "opacity-55")}>
                <span className="block font-sans text-note font-medium text-u-text">{change.summary}</span>
                <span className="mt-0.5 block font-mono text-meta text-u-text3">{targetLineOf(change)}</span>
              </span>
            </button>
            {offered && offered.length > 0 && choice.ticked && (
              <div className="ms-[25px] mt-2 grid gap-1.5">
                <Select
                  aria-label={`Reason for ${change.targetName}`}
                  value={choice.reasonId}
                  onChange={(event) => update(index, { reasonId: event.target.value })}
                >
                  <option value="">Pick a reason</option>
                  {offered.map((reason) => (
                    <option key={reason.id} value={reason.id}>
                      {reason.label}
                    </option>
                  ))}
                </Select>
                <input
                  aria-label={`Note for ${change.targetName}`}
                  value={choice.note}
                  maxLength={500}
                  onChange={(event) => update(index, { note: event.target.value })}
                  placeholder={
                    offered.find((reason) => reason.id === choice.reasonId)?.requiresNote
                      ? "Add a note (this reason asks for one)"
                      : "Add a note (optional)"
                  }
                  className="w-full rounded-u-control border border-u-border-strong bg-u-raised px-2 py-1.5 font-sans text-note text-u-text outline-none focus:border-u-accent"
                />
              </div>
            )}
          </div>
        );
      })}
      <div className="flex flex-wrap items-center gap-2 bg-u-raised px-3 py-2.5">
        <p className="min-w-0 flex-1 font-mono text-meta text-u-text3">{caption}</p>
        <Button size="xs" onClick={handleConfirm} disabled={blocked} loading={confirming}>
          <Icon d={ICONS.check} size={12} />
          Confirm
        </Button>
      </div>
    </section>
  );
}

function targetLineOf(change: ProposedChange): string {
  return change.capability === MOVE_COMPANY
    ? assistantWording.text("assistantChangesCard.companyItsExecutivesStillAt")
    : change.targetName;
}

function ChangesMade({ changes, outcome }: { changes: ProposedChange[]; outcome: ChangesOutcome }) {
  const made = outcome.results.filter((result) => result.applied).length;
  const refused = outcome.results.length - made;
  return (
    <section aria-label="Changes made" className="overflow-hidden rounded-u-chip border border-u-border bg-u-raised">
      <p className="border-b border-u-border px-3 py-2 font-sans text-meta font-medium text-u-text2">
        {made} {made === 1 ? "change" : "changes"} made{refused > 0 ? `, ${refused} could not be made` : ""}
      </p>
      {changes.map((change, index) => {
        const result = outcome.results.find((one) => one.index === index);
        return (
          <div key={`${change.capability}-${change.targetId}`} className="flex items-start gap-2.5 border-b border-u-border px-3 py-2">
            {result?.applied ? (
              <span className="mt-0.5 flex-none text-u-direct">
                <Icon d={ICONS.check} size={13} />
                <span className="sr-only">Made</span>
              </span>
            ) : result ? (
              <span className="mt-0.5 flex-none text-u-offlimits">
                <Icon d={ICONS.close} size={13} />
                <span className="sr-only">Not made</span>
              </span>
            ) : (
              <span className="mt-0.5 size-[13px] flex-none" />
            )}
            <div className="min-w-0 flex-1">
              <p className="font-sans text-note text-u-text">{change.summary}</p>
              {result && !result.applied && (
                <p className="mt-0.5 font-sans text-meta text-u-offlimits">{refusalOf(result.refusedCode)}</p>
              )}
              {!result && <p className="mt-0.5 font-mono text-meta text-u-text3">Not confirmed</p>}
            </div>
          </div>
        );
      })}
    </section>
  );
}

/** A stored refusal is a code alone; worded the way the screens word the same refusal. */
function refusalOf(code: string | null): string {
  return messageForCode(code ?? "INTERNAL_ERROR");
}
