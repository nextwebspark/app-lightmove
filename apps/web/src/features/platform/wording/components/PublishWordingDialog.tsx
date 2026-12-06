import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, FormError, Modal, TextArea, useToast } from "../../../../components/ui";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { useWording } from "../../../../lib/wording/useWording";
import { refreshWording } from "../../../../lib/wording/wordingStore";
import * as wordingApi from "../api/wordingApi";
import type { WordingEntry } from "../api/types";
import { draftTextOf, RELEASE_NOTE_LIMIT } from "../lib/wordingLabels";
import { platformWording } from "../wording";
import { ChangeLines } from "./ChangeLines";

const TEXTS = ["publishBody", "published", "outdatedInRelease"] as const;

/** Review and publish: every draft from and to, a required note; the server asks for a fresh code first. */
export function PublishWordingDialog({
  drafts,
  liveVersion,
  nextVersion,
  onClose,
}: {
  drafts: WordingEntry[];
  liveVersion: number;
  nextVersion: number;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const words = useWording(platformWording, TEXTS);
  const [note, setNote] = useState("");
  const [formError, setFormError] = useState<string | null>(null);

  const publish = useMutation({
    mutationFn: () => wordingApi.publish(note.trim()),
    onSuccess: (release) => {
      void queryClient.invalidateQueries({ queryKey: wordingApi.WORDING_KEY });
      // This tab, too, reads the new wording now rather than at its next check.
      void refreshWording().catch(() => undefined);
      toast.success(words.published({ version: release.version }));
      onClose();
    },
    // The code dialog was closed without a code: nothing happened, and saying so again adds nothing.
    onError: (error) => setFormError(codeOf(error) === "PLATFORM_STEP_UP_REQUIRED" ? null : messageFor(error)),
  });

  const count = `${drafts.length} ${drafts.length === 1 ? "change" : "changes"}`;
  const outdated = drafts.some((entry) => entry.draft?.outdated);
  return (
    <Modal
      open
      onClose={onClose}
      onSubmit={() => publish.mutate()}
      title={`Publish ${count} as release ${nextVersion}`}
      className="md:w-[640px]"
      footer={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" loading={publish.isPending} disabled={!note.trim() || outdated}>
            Publish release {nextVersion}
          </Button>
        </>
      }
    >
      <p className="mb-4 text-body text-u-text2">{words.publishBody({ version: liveVersion })}</p>
      <FormError message={formError} />
      {drafts.map((entry) => (
        <ChangeLines
          key={entry.key}
          where={`${entry.page} › ${entry.area}`}
          textKey={entry.key}
          from={entry.servedText}
          to={draftTextOf(entry) ?? entry.servedText}
          meta={[entry.draft?.note ? `“${entry.draft.note}”` : null, entry.draft?.updatedBy].filter(Boolean).join(" · ")}
          warning={entry.draft?.outdated ? words.outdatedInRelease() : undefined}
        />
      ))}
      <Field label="What this release changes">
        <TextArea
          rows={2}
          maxLength={RELEASE_NOTE_LIMIT}
          value={note}
          placeholder="Recorded with your name, for whoever reads the releases later"
          onChange={(event) => setNote(event.target.value)}
        />
      </Field>
    </Modal>
  );
}
