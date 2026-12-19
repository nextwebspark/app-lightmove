import { useQuery } from "@tanstack/react-query";
import { Button, Modal } from "../../../components/ui";
import { formatInstantDate } from "../../../lib/datetime";
import * as poolApi from "../../candidates/api/poolApi";
import { consentStateOf } from "../../candidates/lib/consentChoice";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import { pipelineWording } from "../wording";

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
            ? askedAt
              ? pipelineWording.text("consentPromptDialog.wasAskedByEmailOnAnd", {
                fullName,
                askedOn: formatInstantDate(askedAt) ?? "",
              })
              : pipelineWording.text("consentPromptDialog.wasAskedByEmailAnd", { fullName })
            : pipelineWording.text("consentPromptDialog.hasntAgreedToBePut", { fullName })}
        </p>
        <p className="text-u-text3">
          {pipelineWording.text("consentPromptDialog.youTrackConsentSoTheir", {
            unitLower: vocabulary.unitLower,
          })}
        </p>
      </div>
    </Modal>
  );
}
