import { useQuery } from "@tanstack/react-query";
import { Button, Modal } from "../../../components/ui";
import { formatInstantDate } from "../../../lib/datetime";
import * as poolApi from "../../candidates/api/poolApi";
import { consentStateOf } from "../../candidates/lib/consentChoice";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";

/**
 * Showing someone with no yes on record to the client, where the firm tracks consent (`PositionShareDialogs.dc.html`, the
 * consent prompt): warn, never block. Record consent opens the consent popup on this position.
 */
export function ConsentPromptDialog({
  projectId,
  personId,
  fullName,
  asked,
  onShowAnyway,
  onRecordConsent,
  onClose,
}: {
  projectId: string;
  personId: string;
  fullName: string;
  /** An email request is waiting for their answer. */
  asked: boolean;
  onShowAnyway: () => void;
  onRecordConsent: () => void;
  onClose: () => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const record = useQuery({
    queryKey: poolApi.PERSON_RECORD_KEY(personId),
    queryFn: ({ signal }) => poolApi.getPerson(personId, signal),
    enabled: asked,
  });
  const askedAt = asked ? consentStateOf(record.data?.privacy, projectId).asked?.at : null;
  const first = fullName.split(" ")[0] ?? fullName;
  return (
    <Modal
      open
      onClose={onClose}
      title={`No consent from ${first} yet`}
      className="md:w-[460px]"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button variant="secondary" onClick={onShowAnyway}>
            Show anyway
          </Button>
          <Button onClick={onRecordConsent}>Record consent</Button>
        </>
      }
    >
      <div className="flex flex-col gap-2.5 pb-1 text-body">
        <p className="text-u-text2">
          {asked
            ? `${fullName} was asked by email${askedAt ? ` on ${formatInstantDate(askedAt) ?? ""}` : ""} and hasn't answered.`
            : `${fullName} hasn't agreed to be put forward for this position.`}
        </p>
        <p className="text-u-text3">
          You track consent, so their yes should come before the {vocabulary.unitLower} sees their profile. Record consent saves
          their answer and its proof; Show anyway shows them now, and the audit log notes it.
        </p>
      </div>
    </Modal>
  );
}
