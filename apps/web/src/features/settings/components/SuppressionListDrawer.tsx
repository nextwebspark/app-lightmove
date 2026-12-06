import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Field, Input, LinesSkeleton, Modal, TextArea, useToast } from "../../../components/ui";
import { ChoiceCardGroup } from "../../../components/ui/ChoiceCardGroup";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { Drawer } from "../../../components/ui/Drawer";
import { PanelCloseButton } from "../../../components/ui/PanelCloseButton";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import * as dataRetentionApi from "../api/dataRetentionApi";
import type { Suppression } from "../api/dataRetentionApi";
import {
  dayOf,
  linkedinProfileProblem,
  suppressionKindLabel,
  suppressionReasonLabel,
  suppressionRemoveBody,
} from "../lib/dataRetention";
import { settingsWording } from "../wording";

const NOTE_LIMIT = 500;

const REASON_OPTIONS = [
  { value: "manual", title: "Added by an admin", body: "Your firm's own decision, such as a client's board member." },
  { value: "objected", title: "Objected", body: "They asked not to be processed or contacted." },
] as const;

/**
 * The people no door may file again (`SettingsDataRetention.dc.html`, `dataDrawer=suppression`). Each entry is a one-way
 * hash of a profile or an address, so a row says only its kind, reason, note and who added it when; lifting one lets
 * that person back in.
 */
export function SuppressionListDrawer({ onClose }: { onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [adding, setAdding] = useState(false);
  const [removing, setRemoving] = useState<Suppression | null>(null);

  const list = useQuery({
    queryKey: dataRetentionApi.SUPPRESSIONS_KEY,
    queryFn: ({ signal }) => dataRetentionApi.getSuppressions(signal),
  });
  const remove = useMutation({
    mutationFn: (suppressionId: string) => dataRetentionApi.removeSuppression(suppressionId),
    onSuccess: () => {
      setRemoving(null);
      void queryClient.invalidateQueries({ queryKey: dataRetentionApi.SUPPRESSIONS_KEY });
      toast(settingsWording.text("suppressionListDrawer.removedFromTheSuppressionListToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  return (
    <Drawer open onClose={onClose} label="Suppression list" wide>
      <PanelCloseButton onClose={onClose} />
      <div className="flex-none border-b border-u-border px-5 py-4 pr-12">
        <h2 className="text-lead font-semibold text-u-text">Suppression list</h2>
        <p className="mt-0.5 font-mono text-meta text-u-text3">
          {settingsWording.text("suppressionListDrawer.peopleNobodyInYourWorkspace")}
        </p>
      </div>
      <div className="flex flex-none items-center border-b border-u-border px-5 py-2.5">
        <Button variant="secondary" size="sm" onClick={() => setAdding(true)}>
          <Icon d={ICONS.plus} size={14} />
          Add to suppression list
        </Button>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto px-5 pb-5">
        {list.isError ? (
          <p className="pt-4 text-note text-u-text3">{messageFor(list.error)}</p>
        ) : list.isPending ? (
          <div className="pt-4">
            <LinesSkeleton />
          </div>
        ) : list.data.length === 0 ? (
          <p className="pt-7 text-center font-mono text-meta text-u-text3">
            {settingsWording.text("suppressionListDrawer.nobodyIsOnTheList")}
          </p>
        ) : (
          <div role="table" aria-label="Suppression list">
            {list.data.map((entry, index) => (
              <div
                key={entry.id}
                role="row"
                className={cn("grid grid-cols-[minmax(0,1fr)_auto] gap-3 py-3", index > 0 && "border-t border-u-border")}
              >
                <div role="cell" className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span
                      className={cn(
                        "inline-flex rounded-full px-2 py-0.5 font-mono text-eyebrow font-semibold uppercase tracking-[.05em]",
                        entry.kind === "email" ? "bg-u-adjacent-tint text-u-adjacent" : "border border-u-border text-u-text2",
                      )}
                    >
                      {suppressionKindLabel(entry.kind)}
                    </span>
                    <span
                      className={cn(
                        "text-meta font-medium",
                        entry.reason === "erased" ? "text-u-offlimits" : entry.reason === "objected" ? "text-u-signal" : "text-u-text2",
                      )}
                    >
                      {suppressionReasonLabel(entry.reason)}
                    </span>
                  </div>
                  <p
                    title={entry.note ?? undefined}
                    className={cn("mt-1 line-clamp-2 text-note", entry.note ? "text-u-text" : "text-u-text3")}
                  >
                    {entry.note || "No note"}
                  </p>
                  <div className="mt-0.5 truncate font-mono text-meta text-u-text3">
                    {[entry.addedBy?.name, dayOf(entry.createdAt)].filter(Boolean).join(" · ")}
                  </div>
                </div>
                <span role="cell" className="self-center">
                  <Button variant="ghost" size="xs" className="text-u-offlimits" onClick={() => setRemoving(entry)}>
                    Remove
                  </Button>
                </span>
              </div>
            ))}
          </div>
        )}
      </div>

      {adding && <AddSuppressionModal onClose={() => setAdding(false)} />}
      <ConfirmDialog
        open={removing !== null}
        title="Remove from the suppression list?"
        confirmLabel="Remove"
        pending={remove.isPending}
        onConfirm={() => removing && remove.mutate(removing.id)}
        onClose={() => setRemoving(null)}
      >
        <p>{removing ? suppressionRemoveBody(removing.reason) : ""}</p>
        <p className="font-mono text-meta text-u-text3">
          {settingsWording.text("suppressionListDrawer.theAuditLogRecordsThat")}
        </p>
      </ConfirmDialog>
    </Drawer>
  );
}

function AddSuppressionModal({ onClose }: { onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [linkedinUrl, setLinkedinUrl] = useState("");
  const [email, setEmail] = useState("");
  const [reason, setReason] = useState<"manual" | "objected">("manual");
  const [note, setNote] = useState("");
  const [linkedinError, setLinkedinError] = useState<string | null>(null);

  const add = useMutation({
    mutationFn: () =>
      dataRetentionApi.addSuppression({
        linkedinUrl: linkedinUrl.trim() || null,
        email: email.trim() || null,
        reason,
        note: note.trim() || null,
      }),
    onSuccess: (added) => {
      void queryClient.invalidateQueries({ queryKey: dataRetentionApi.SUPPRESSIONS_KEY });
      toast(added.length === 2
        ? settingsWording.text("suppressionListDrawer.addedTheProfileAndTheToast")
        : settingsWording.text("suppressionListDrawer.addedToTheSuppressionListToast"));
      onClose();
    },
    onError: (error) => {
      const onProfile = error instanceof ApiRequestError ? error.fieldErrors.linkedinUrl : undefined;
      if (onProfile) setLinkedinError(onProfile);
      else toast.error(messageFor(error));
    },
  });

  const canAdd = linkedinUrl.trim() !== "" || email.trim() !== "";
  const handleAdd = () => {
    const problem = linkedinProfileProblem(linkedinUrl);
    setLinkedinError(problem);
    if (!problem && canAdd) add.mutate();
  };

  return (
    <Modal
      open
      onClose={onClose}
      dismissible={!add.isPending}
      title="Add to suppression list"
      subtitle={settingsWording.text("suppressionListDrawer.nobodyInYourWorkspaceCan")}
      footer={
        <>
          <Button variant="secondary" disabled={add.isPending} onClick={onClose}>
            Cancel
          </Button>
          <Button disabled={!canAdd} loading={add.isPending} onClick={handleAdd}>
            Add to list
          </Button>
        </>
      }
    >
      <Field label="LinkedIn profile" error={linkedinError ?? undefined}>
        <Input
          value={linkedinUrl}
          invalid={linkedinError !== null}
          placeholder="linkedin.com/in/…"
          maxLength={500}
          onChange={(event) => {
            setLinkedinUrl(event.target.value);
            setLinkedinError(null);
          }}
        />
      </Field>
      <Field label="Email" hint={settingsWording.text("suppressionListDrawer.giveOneOrBothThey")}>
        <Input
          type="email"
          value={email}
          placeholder="name@company.com"
          maxLength={320}
          onChange={(event) => setEmail(event.target.value)}
        />
      </Field>
      <div className="mb-4">
        <span className="mb-1.5 block type-micro-label font-mono text-u-text3">Reason</span>
        <ChoiceCardGroup label="Reason" options={REASON_OPTIONS} value={reason} onChange={setReason} />
      </div>
      <Field label={`Note · ${note.length} / ${NOTE_LIMIT}`}>
        <TextArea
          rows={3}
          value={note}
          maxLength={NOTE_LIMIT}
          placeholder="Who this is and why, for whoever reads the list later"
          onChange={(event) => setNote(event.target.value)}
        />
      </Field>
    </Modal>
  );
}
