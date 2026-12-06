import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, LinesSkeleton, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { Drawer } from "../../../components/ui/Drawer";
import { PanelCloseButton } from "../../../components/ui/PanelCloseButton";
import { SelectionCheckbox } from "../../../components/ui/SelectionCheckbox";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { POOL_KEY } from "../../candidates/api/poolApi";
import * as dataRetentionApi from "../api/dataRetentionApi";
import type { RetentionDuePerson } from "../api/dataRetentionApi";
import {
  dayOf,
  deleteTitle,
  dueEmptyBody,
  dueSubtitle,
  erasedToast,
  lastActivityPhrase,
  namesSentence,
  peopleCount,
  positionsPhrase,
} from "../lib/dataRetention";
import { settingsWording } from "../wording";

/**
 * The people past the saved period, for an admin to delete or keep (`SettingsDataRetention.dc.html`, `dataDrawer=due`).
 * Nothing leaves without this review; a delete is the same erasure as Candidates' own, never suppressing anyone, since
 * passing the period is no objection.
 */
export function DueForDeletionDrawer({ savedMonths, onClose }: { savedMonths: number | null; onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
  const [confirming, setConfirming] = useState(false);

  const due = useQuery({
    queryKey: dataRetentionApi.RETENTION_DUE_KEY,
    queryFn: ({ signal }) => dataRetentionApi.getRetentionDue(signal),
  });
  const people = due.data?.people ?? [];
  const chosen = people.filter((person) => selected.has(person.personId));

  const settle = () => {
    setSelected(new Set());
    void queryClient.invalidateQueries({ queryKey: dataRetentionApi.RETENTION_DUE_KEY });
  };
  const keep = useMutation({
    mutationFn: () => dataRetentionApi.keepDue(chosen.map((person) => person.personId)),
    onSuccess: ({ kept }) => {
      settle();
      toast(settingsWording.text("dueForDeletionDrawer.keptForAnotherMonthsToast", {
        peopleCount: peopleCount(kept),
        savedMonths,
      }));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const erase = useMutation({
    mutationFn: () => dataRetentionApi.eraseDue(chosen.map((person) => person.personId)),
    onSuccess: (result) => {
      setConfirming(false);
      settle();
      void queryClient.invalidateQueries({ queryKey: POOL_KEY });
      toast(erasedToast(result));
    },
    onError: (error) => {
      setConfirming(false);
      settle();
      void queryClient.invalidateQueries({ queryKey: POOL_KEY });
      toast.error(messageFor(error));
    },
  });

  const toggle = (personId: string) =>
    setSelected((current) => {
      const next = new Set(current);
      if (next.has(personId)) next.delete(personId);
      else next.add(personId);
      return next;
    });
  const allOn = people.length > 0 && chosen.length === people.length;
  const toggleAll = () => setSelected(allOn ? new Set() : new Set(people.map((person) => person.personId)));
  const hasRows = savedMonths !== null && people.length > 0;

  return (
    <Drawer open onClose={onClose} label="Due for deletion" wide>
      <PanelCloseButton onClose={onClose} />
      <div className="flex-none border-b border-u-border px-5 py-4 pr-12">
        <div className="flex items-center gap-2">
          <h2 className="text-lead font-semibold text-u-text">Due for deletion</h2>
          {hasRows && due.data && (
            <span className="rounded-u-control bg-u-signal-tint px-1.5 py-px font-mono text-eyebrow text-u-signal">
              {peopleCount(due.data.total)}
            </span>
          )}
        </div>
        <p className="mt-0.5 font-mono text-meta text-u-text3">{dueSubtitle(savedMonths)}</p>
      </div>
      {hasRows && (
        <div className="flex flex-none flex-wrap items-center gap-2.5 border-b border-u-border px-5 py-2.5">
          <SelectionCheckbox
            label="Select everyone due"
            checked={allOn}
            indeterminate={!allOn && chosen.length > 0}
            onChange={toggleAll}
          />
          <span className="min-w-0 flex-1 font-mono text-meta text-u-text3">
            {chosen.length === 0
              ? settingsWording.text("dueForDeletionDrawer.selectPeopleToActOn")
              : settingsWording.text("dueForDeletionDrawer.selected", {
                chosenCount: chosen.length,
              })}
          </span>
          <Button
            variant="secondary"
            size="sm"
            disabled={chosen.length === 0}
            loading={keep.isPending}
            title={`Keep for another ${savedMonths} months from today`}
            onClick={() => keep.mutate()}
          >
            Keep
          </Button>
          <Button variant="danger" size="sm" disabled={chosen.length === 0} onClick={() => setConfirming(true)}>
            Delete selected
          </Button>
        </div>
      )}

      <div className="min-h-0 flex-1 overflow-y-auto px-5 pb-5">
        {due.isError ? (
          <p className="pt-4 text-note text-u-text3">{messageFor(due.error)}</p>
        ) : due.isPending ? (
          <div className="pt-4">
            <LinesSkeleton />
          </div>
        ) : hasRows ? (
          <div role="table" aria-label="Due for deletion">
            {people.map((person, index) => (
              <DueRow
                key={person.personId}
                person={person}
                first={index === 0}
                checked={selected.has(person.personId)}
                onToggle={() => toggle(person.personId)}
              />
            ))}
            {due.data.total > people.length && (
              <p className="mt-3 font-mono text-meta text-u-text3">
                {settingsWording.text("dueForDeletionDrawer.showingTheUntouchedLongestOf", {
                  peopleCount: people.length,
                  total: due.data.total,
                })}
              </p>
            )}
          </div>
        ) : (
          <div className="mt-5 rounded-u-card border border-dashed border-u-border-strong bg-u-raised px-5 py-6 text-center">
            <span className="mx-auto mb-2.5 grid size-9 place-items-center rounded-u-card bg-u-direct-tint text-u-direct">
              <Icon d={ICONS.check} size={17} />
            </span>
            <div className="text-note font-semibold text-u-text">
              {settingsWording.text("dueForDeletionDrawer.nobodyIsDueForDeletion")}
            </div>
            <p className="mx-auto mt-1 max-w-[380px] font-mono text-meta text-u-text3">{dueEmptyBody(savedMonths)}</p>
          </div>
        )}
      </div>

      <ConfirmDialog
        open={confirming && chosen.length > 0}
        title={deleteTitle(chosen.length)}
        confirmLabel="Delete permanently"
        pending={erase.isPending}
        onConfirm={() => erase.mutate()}
        onClose={() => setConfirming(false)}
      >
        <p>
          <b className="font-semibold text-u-text">{namesSentence(chosen.map((person) => person.fullName))}</b> and
          everything Uncava holds about them go now: profile, contacts, notes, documents, emails, meetings and
          recordings, on every position. This cannot be undone.
        </p>
        <p className="font-mono text-meta text-u-text3">
          {settingsWording.text("dueForDeletionDrawer.theAuditLogRecordsThat")}
        </p>
      </ConfirmDialog>
    </Drawer>
  );
}

function DueRow({
  person,
  first,
  checked,
  onToggle,
}: {
  person: RetentionDuePerson;
  first: boolean;
  checked: boolean;
  onToggle: () => void;
}) {
  const meta = [person.title, person.employer].filter(Boolean).join(" · ");
  const when = [
    dayOf(person.lastActivityAt),
    lastActivityPhrase(person.lastActivityKind),
    positionsPhrase(person.positions),
    person.ownerName ?? "No owner",
  ].join(" · ");
  return (
    <div
      role="row"
      className={cn(
        "grid grid-cols-[24px_minmax(0,1fr)] items-center gap-3 py-2.5",
        !first && "border-t border-u-border",
        checked && "bg-u-accent-tint",
      )}
    >
      <span role="cell">
        <SelectionCheckbox label={`Select ${person.fullName}`} checked={checked} onChange={onToggle} />
      </span>
      <div role="cell" className="min-w-0">
        <div className="truncate text-note font-medium text-u-text">{person.fullName}</div>
        {meta && <div className="truncate font-mono text-meta text-u-text3">{meta}</div>}
        <div className="truncate font-mono text-meta text-u-text2">{when}</div>
      </div>
    </div>
  );
}
