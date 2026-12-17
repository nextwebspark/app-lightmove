import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { Field, FormError, TextArea, useToast } from "../../../../components/ui";
import { ConfirmDialog } from "../../../../components/ui/ConfirmDialog";
import { messageFor } from "../../../../lib/errorCodes";
import * as poolApi from "../../api/poolApi";
import type { PersonRecord } from "../../api/types";
import { candidatesWording } from "../../wording";

const REASON_LIMIT = 500;

/**
 * Restrict processing (`Candidates.dc.html`'s dialog, GDPR Art. 18): what is on file stays, and nothing uses it until
 * someone on the team lifts it. The suppression list is offered, unticked — restricting is not yet an objection.
 */
export function RestrictProcessingDialog({
  person,
  onClose,
  onRestricted,
}: {
  person: PersonRecord;
  onClose: () => void;
  onRestricted: (record: PersonRecord) => void;
}) {
  const toast = useToast();
  const [reason, setReason] = useState("");
  const [suppress, setSuppress] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const restricting = useMutation({
    mutationFn: () => poolApi.setProcessingRestriction(person.personId, true, reason.trim(), suppress),
    onSuccess: (record) => {
      toast.success(suppress
        ? candidatesWording.text("restrictProcessingDialog.processingRestrictedAndAddedToToast")
        : candidatesWording.text("restrictProcessingDialog.processingRestrictedToast"));
      onRestricted(record);
    },
    onError: (failure) => setError(messageFor(failure)),
  });

  return (
    <ConfirmDialog
      open
      tone="primary"
      title={`Restrict processing for ${person.fullName}`}
      confirmLabel="Restrict"
      pending={restricting.isPending}
      confirmDisabled={!reason.trim()}
      onConfirm={() => restricting.mutate()}
      onClose={onClose}
    >
      <FormError message={error} />
      <p>{candidatesWording.text("restrictProcessingDialog.uncavaKeepsWhatsOnFile")}</p>
      <Field
        label="Reason"
        action={<span className="text-meta text-u-text3">{`${reason.length} / ${REASON_LIMIT}`}</span>}
        hint={candidatesWording.text("restrictProcessingDialog.shownOnTheDrawerTo")}
      >
        <TextArea
          value={reason}
          onChange={(event) => setReason(event.target.value.slice(0, REASON_LIMIT))}
          rows={3}
          maxLength={REASON_LIMIT}
          placeholder="e.g. Asked on 20 Sep what we hold about her; restricted until we reply"
          autoFocus
        />
      </Field>
      <label className="flex cursor-pointer items-start gap-2.5 rounded-u-card border border-u-border p-2.5">
        <input
          type="checkbox"
          checked={suppress}
          onChange={(event) => setSuppress(event.target.checked)}
          className="mt-0.5 accent-u-accent-solid"
        />
        <span className="flex flex-col">
          <span className="text-body font-medium text-u-text">
            Also add them to the suppression list, so no one can add them again
          </span>
          <span className="text-note text-u-text3">{suppressionLineOf(person)}</span>
        </span>
      </label>
    </ConfirmDialog>
  );
}

function suppressionLineOf(person: PersonRecord): string {
  const hasEmails = person.contacts.emails.length > 0;
  if (person.linkedinUrl && hasEmails) {
    return candidatesWording.text("restrictProcessingDialog.theirLinkedinProfileAndEmailAddresses");
  }
  if (person.linkedinUrl) return candidatesWording.text("restrictProcessingDialog.theirLinkedinProfileIsKept");
  if (hasEmails) return candidatesWording.text("restrictProcessingDialog.theirEmailAddressesAreKept");
  return candidatesWording.text("restrictProcessingDialog.thereIsNoLinkedinProfile");
}
