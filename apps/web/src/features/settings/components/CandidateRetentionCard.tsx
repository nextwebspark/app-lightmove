import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { Button, Select, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import { dataRetentionDocsUrl } from "../../../lib/links";
import { useAddressedPanel } from "../../../lib/useAddressedPanel";
import * as dataRetentionApi from "../api/dataRetentionApi";
import type { CandidateRetention } from "../api/dataRetentionApi";
import {
  consentClocksNote,
  NEVER,
  dueSummary,
  neverContactedNote,
  peopleCount,
  periodLabel,
  retentionNote,
  savedToast,
  suppressionSummary,
} from "../lib/dataRetention";
import { DueForDeletionDrawer } from "./DueForDeletionDrawer";
import { SettingsCard } from "./SettingsCard";
import { SuppressionListDrawer } from "./SuppressionListDrawer";
import { settingsWording } from "../wording";

/** `?list=due` or `?list=suppression`: which of the card's two lists is open in its drawer. */
export const RETENTION_LIST_PARAM = "list";

/**
 * How long a candidate nobody is working with stays, and the two lists that follow from it
 * (`SettingsDataRetention.dc.html`): who is due for deletion, and who may never be added again, each in a drawer.
 */
export function CandidateRetentionCard({ saved }: { saved: CandidateRetention }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [choice, setChoice] = useState<number | null>(saved.months);
  const list = useAddressedPanel(RETENTION_LIST_PARAM);

  const due = useQuery({
    queryKey: dataRetentionApi.RETENTION_DUE_KEY,
    queryFn: ({ signal }) => dataRetentionApi.getRetentionDue(signal),
  });
  const suppressions = useQuery({
    queryKey: dataRetentionApi.SUPPRESSIONS_KEY,
    queryFn: ({ signal }) => dataRetentionApi.getSuppressions(signal),
  });
  const save = useMutation({
    mutationFn: () => dataRetentionApi.putCandidateRetention(choice),
    onSuccess: (next) => {
      queryClient.setQueryData(dataRetentionApi.CANDIDATE_RETENTION_KEY, next);
      void queryClient.invalidateQueries({ queryKey: dataRetentionApi.RETENTION_DUE_KEY });
      toast(savedToast(next.months));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const dueTotal = saved.months !== null ? (due.data?.total ?? 0) : 0;

  return (
    <SettingsCard
      title="Candidate retention"
      description={settingsWording.text("candidateRetentionCard.howLongACandidateStays")}
      learnMoreHref={dataRetentionDocsUrl("candidate-retention")}
      footerAction={
        <Button
          type="button"
          size="md"
          loading={save.isPending}
          disabled={choice === saved.months}
          onClick={() => save.mutate()}
        >
          Save changes
        </Button>
      }
    >
      <label className="mt-3.5 flex flex-wrap items-center gap-2.5 text-note text-u-text2">
        <span>Keep candidates untouched for</span>
        <Select
          aria-label="Retention period"
          density="compact"
          className="w-auto"
          value={choice === null ? NEVER : String(choice)}
          onChange={(event) => setChoice(event.target.value === NEVER ? null : Number(event.target.value))}
        >
          {saved.options.map((months) => (
            <option key={months} value={months}>
              {periodLabel(months)}
            </option>
          ))}
          <option value={NEVER}>{periodLabel(null)}</option>
        </Select>
      </label>
      <p className="mt-2 font-mono text-meta text-u-text3">
        {saved.consentClocks ? consentClocksNote() : retentionNote(choice)}
      </p>
      {saved.neverContactedMonths !== null && (
        <p className="mt-0.5 font-mono text-meta text-u-text3">{neverContactedNote(saved.neverContactedMonths)}</p>
      )}

      <div className="mt-3.5 divide-y divide-u-border rounded-u-chip border border-u-border bg-u-surface">
        <ListRow
          title="Due for deletion"
          summary={due.isError ? messageFor(due.error) : due.isSuccess ? dueSummary(saved.months, dueTotal) : null}
          count={dueTotal > 0 ? peopleCount(dueTotal) : null}
          action={
            saved.months !== null && (
              <Button variant="secondary" size="sm" onClick={() => list.open("due")}>
                Review
              </Button>
            )
          }
        />
        <ListRow
          title="Suppression list"
          summary={
            suppressions.isError
              ? messageFor(suppressions.error)
              : suppressions.isSuccess
                ? suppressionSummary(suppressions.data.length)
                : null
          }
          action={
            <Button variant="secondary" size="sm" onClick={() => list.open("suppression")}>
              Manage
            </Button>
          }
        />
      </div>

      {list.value === "due" && <DueForDeletionDrawer savedMonths={saved.months} onClose={list.close} />}
      {list.value === "suppression" && <SuppressionListDrawer onClose={list.close} />}
    </SettingsCard>
  );
}

function ListRow({
  title,
  summary,
  count,
  action,
}: {
  title: string;
  summary: string | null;
  count?: string | null;
  action: ReactNode;
}) {
  return (
    <div className="flex flex-wrap items-center gap-3 px-3 py-2.5">
      <div className="min-w-0 flex-1">
        <div className="text-note font-medium text-u-text">{title}</div>
        <div className="mt-0.5 min-h-4 font-mono text-meta text-u-text3">{summary}</div>
      </div>
      {count && (
        <span className="rounded-u-control bg-u-signal-tint px-1.5 py-px font-mono text-eyebrow text-u-signal">{count}</span>
      )}
      {action}
    </div>
  );
}
