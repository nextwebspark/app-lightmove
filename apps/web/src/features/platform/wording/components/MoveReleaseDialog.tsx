import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, FormError, Modal, TextArea, useToast } from "../../../../components/ui";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { useWording } from "../../../../lib/wording/useWording";
import { refreshWording } from "../../../../lib/wording/wordingStore";
import * as wordingApi from "../api/wordingApi";
import { RELEASE_NOTE_LIMIT } from "../lib/wordingLabels";
import { platformWording } from "../wording";

const TEXTS = ["moveBody", "moved"] as const;

/** Roll back to an earlier release, or put a later one live again: always with a reason and a fresh code. */
export function MoveReleaseDialog({ version, liveVersion, onClose }: { version: number; liveVersion: number; onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const words = useWording(platformWording, TEXTS);
  const [reason, setReason] = useState("");
  const [formError, setFormError] = useState<string | null>(null);
  const back = version < liveVersion;
  const action = back ? `Roll back to release ${version}` : `Put release ${version} live`;

  const move = useMutation({
    mutationFn: () => wordingApi.putLive(version, reason.trim()),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: wordingApi.WORDING_KEY });
      void refreshWording().catch(() => undefined);
      toast.success(words.moved({ version }));
      onClose();
    },
    onError: (error) => setFormError(codeOf(error) === "PLATFORM_STEP_UP_REQUIRED" ? null : messageFor(error)),
  });

  return (
    <Modal
      open
      onClose={onClose}
      onSubmit={() => move.mutate()}
      title={action}
      footer={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" loading={move.isPending} disabled={!reason.trim()}>
            {action}
          </Button>
        </>
      }
    >
      <p className="mb-4 text-body text-u-text2">{words.moveBody({ version, live: liveVersion })}</p>
      <FormError message={formError} />
      <Field label={back ? "Why roll back" : "Why put it live again"}>
        <TextArea
          rows={3}
          maxLength={RELEASE_NOTE_LIMIT}
          autoFocus
          value={reason}
          placeholder="Recorded with your name, for whoever reads the releases later"
          onChange={(event) => setReason(event.target.value)}
        />
      </Field>
    </Modal>
  );
}
