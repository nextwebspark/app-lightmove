import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, Input, Toggle, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { messageFor } from "../../../lib/errorCodes";
import { dataRetentionDocsUrl } from "../../../lib/links";
import { POOL_KEY } from "../../candidates/api/poolApi";
import * as dataRetentionApi from "../api/dataRetentionApi";
import type { CandidateRetention } from "../api/dataRetentionApi";
import {
  neverContactedAutoNote,
  neverContactedDeleteTitle,
  neverContactedDescription,
  neverContactedErasedToast,
  neverContactedSummary,
  peopleCount,
  typedCountMatches,
} from "../lib/dataRetention";
import { SettingsCard } from "./SettingsCard";

const AUTO_LABEL = "Delete automatically every day";

/**
 * The never-contacted rule (#1490): nobody is deleted on it unless an admin presses Delete, or switches on the daily
 * deletion, each behind its own warning. The count is read fresh, since it is the number the admin types back.
 */
export function NeverContactedCard({ saved }: { saved: CandidateRetention }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [confirmingAuto, setConfirmingAuto] = useState(false);
  const [deleting, setDeleting] = useState<number | null>(null);
  const [typed, setTyped] = useState("");

  const due = useQuery({
    queryKey: dataRetentionApi.NEVER_CONTACTED_KEY,
    queryFn: ({ signal }) => dataRetentionApi.getNeverContactedDue(signal),
  });
  const switchAuto = useMutation({
    mutationFn: (autoErase: boolean) => dataRetentionApi.putNeverContactedAutoErase(autoErase),
    onSuccess: (next) => {
      setConfirmingAuto(false);
      queryClient.setQueryData(dataRetentionApi.CANDIDATE_RETENTION_KEY, next);
      toast(next.neverContactedAutoErase ? "Daily deletion turned on" : "Daily deletion turned off");
    },
    onError: (error) => {
      setConfirmingAuto(false);
      toast.error(messageFor(error));
    },
  });
  const settle = () => {
    setDeleting(null);
    setTyped("");
    void queryClient.invalidateQueries({ queryKey: dataRetentionApi.NEVER_CONTACTED_KEY });
    void queryClient.invalidateQueries({ queryKey: dataRetentionApi.RETENTION_DUE_KEY });
    void queryClient.invalidateQueries({ queryKey: POOL_KEY });
  };
  const erase = useMutation({
    mutationFn: (confirmed: number) => dataRetentionApi.eraseNeverContacted(confirmed),
    onSuccess: (result) => {
      settle();
      toast(neverContactedErasedToast(result));
    },
    onError: (error) => {
      settle();
      toast.error(messageFor(error));
    },
  });

  const months = saved.neverContactedMonths;
  if (months === null) return null;
  const total = due.data?.total ?? 0;

  return (
    <SettingsCard
      title="Never-contacted candidates"
      description={neverContactedDescription(months)}
      learnMoreHref={dataRetentionDocsUrl("candidate-retention")}
    >
      <div className="mt-3.5 flex flex-wrap items-center gap-3 rounded-u-chip border border-u-border bg-u-surface px-3 py-2.5">
        <div className="min-w-0 flex-1">
          <div className="text-note font-medium text-u-text">Matching today</div>
          <div className="mt-0.5 min-h-4 font-mono text-meta text-u-text3">
            {due.isError ? messageFor(due.error) : due.isSuccess ? neverContactedSummary(total) : null}
          </div>
        </div>
        {total > 0 && (
          <span className="rounded-u-control bg-u-signal-tint px-1.5 py-px font-mono text-eyebrow text-u-signal">
            {peopleCount(total)}
          </span>
        )}
        <Button
          variant="secondary"
          size="sm"
          disabled={!due.isSuccess || total === 0 || erase.isPending}
          onClick={() => setDeleting(total)}
        >
          Delete…
        </Button>
      </div>

      <div className="mt-3.5 flex items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="text-note font-medium text-u-text">{AUTO_LABEL}</div>
          <p className="mt-0.5 text-note text-u-text3">{neverContactedAutoNote(saved.neverContactedAutoErase)}</p>
        </div>
        <Toggle
          label={AUTO_LABEL}
          checked={saved.neverContactedAutoErase}
          disabled={switchAuto.isPending}
          onChange={(next) => {
            if (switchAuto.isPending) return;
            if (next) setConfirmingAuto(true);
            else switchAuto.mutate(false);
          }}
        />
      </div>

      <ConfirmDialog
        open={confirmingAuto}
        title="Delete never-contacted candidates every day?"
        confirmLabel="Turn on daily deletion"
        pending={switchAuto.isPending}
        onConfirm={() => switchAuto.mutate(true)}
        onClose={() => setConfirmingAuto(false)}
      >
        <p>
          Every night Uncava permanently deletes anyone {neverContactedDescription(months).toLowerCase()} Nobody
          reviews them first, and they cannot be brought back.
        </p>
        <p>
          Your firm is responsible for this choice. Only turn it on if your retention policy says these people should
          go.
        </p>
        <p className="font-mono text-meta text-u-text3">
          Anyone you Keep in Due for deletion is never deleted by this. The audit log records each deletion, never the
          name.
        </p>
      </ConfirmDialog>

      <ConfirmDialog
        open={deleting !== null}
        title={neverContactedDeleteTitle(deleting ?? 0)}
        confirmLabel="Delete permanently"
        pending={erase.isPending}
        confirmDisabled={deleting === null || !typedCountMatches(deleting, typed)}
        onConfirm={() => deleting !== null && erase.mutate(deleting)}
        onClose={() => {
          setDeleting(null);
          setTyped("");
        }}
      >
        <p>
          Everyone who matches goes now, with everything Uncava holds about them: profile, contacts, notes, documents,
          emails, meetings and recordings, on every position. This cannot be undone.
        </p>
        <p className="font-mono text-meta text-u-text3">
          Anyone touched since this count was read is kept. The audit log records each deletion under your name, never
          theirs. Copies in Uncava's backups age out within 30 days.
        </p>
        <p>
          Type <b className="font-semibold text-u-text">{deleting}</b> to confirm.
        </p>
        <Field label="Number of candidates">
          <Input
            value={typed}
            onChange={(event) => setTyped(event.target.value)}
            inputMode="numeric"
            autoComplete="off"
            autoFocus
          />
        </Field>
      </ConfirmDialog>
    </SettingsCard>
  );
}
