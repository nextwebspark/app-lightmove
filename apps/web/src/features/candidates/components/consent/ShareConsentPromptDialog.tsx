import { formatInstantDate } from "../../../../lib/datetime";
import { Button } from "../../../../components/ui";
import { Modal } from "../../../../components/ui/Modal";
import type { ShareConsentRow } from "../../api/shareConsentApi";
import { useWorkspaceVocabulary } from "../../../workspace/lib/vocabulary";
import { candidatesWording } from "../../wording";

/**
 * Turning client visibility on for someone with no consent to share (`Position.dc.html`, `sharePrompt`): warn, never
 * block. Visibility starts on, so nothing here claims nothing was shared.
 */
export function ShareConsentPromptDialog({
  fullName,
  clientName,
  row,
  busy,
  onAskFirst,
  onShowAnyway,
  onClose,
}: {
  fullName: string;
  clientName: string;
  row: ShareConsentRow | undefined;
  busy?: boolean;
  onAskFirst: () => void;
  onShowAnyway: () => void;
  onClose: () => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const asked = !!row?.requestOpenUntil;
  return (
    <Modal
      open
      onClose={onClose}
      dismissible={!busy}
      title={`No consent to share with ${clientName} yet`}
      footer={
        <>
          <Button variant="secondary" disabled={busy} onClick={onClose}>
            Cancel
          </Button>
          <Button variant="secondary" disabled={busy} onClick={onShowAnyway}>
            Show anyway
          </Button>
          <Button loading={busy} onClick={onAskFirst}>
            Ask first
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-2 text-body text-u-text2">
        <p>
          {asked
            ? candidatesWording.text("shareConsentPromptDialog.wasAskedOnWhetherYou", {
              fullName,
              instantDate: formatInstantDate(row?.requestedAt ?? null) ?? "",
              clientName,
            })
            : candidatesWording.text("shareConsentPromptDialog.hasntAgreedToTheirProfile", { fullName, clientName })}
        </p>
        <p>
          {candidatesWording.text("shareConsentPromptDialog.askFirstEmailsThemA", {
            unitLower: vocabulary.unitLower ?? "",
          })}
        </p>
      </div>
    </Modal>
  );
}
