import { Button, Modal } from "../../../components/ui";
import type { OAuthGrant } from "../api/types";
import { settingsWording } from "../wording";

export function DisconnectAiAppModal({
  grant,
  ownGrant,
  disconnecting,
  onConfirm,
  onClose,
}: {
  grant: OAuthGrant;
  ownGrant: boolean;
  disconnecting: boolean;
  onConfirm: () => void;
  onClose: () => void;
}) {
  return (
    <Modal
      open
      onClose={onClose}
      title={`Disconnect ${grant.clientName}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button
            variant="danger"
            loading={disconnecting}
            onClick={onConfirm}
          >
            Disconnect
          </Button>
        </>
      }
    >
      <p className="text-[13px] text-u-text2">
        {ownGrant
          ? settingsWording.text("disconnectAiAppModal.yourAppLosesAccessAtOnce", { clientName: grant.clientName })
          : settingsWording.text("disconnectAiAppModal.theirAppLosesAccessAtOnce", {
            ownerName: grant.ownerName,
            clientName: grant.clientName,
          })}
      </p>
    </Modal>
  );
}
