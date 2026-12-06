import { Button, Modal } from "../../../components/ui";
import type { ApiKey } from "../api/types";
import { settingsWording } from "../wording";

export function RevokeApiKeyModal({
  apiKey,
  ownKey,
  revoking,
  onConfirm,
  onClose,
}: {
  apiKey: ApiKey;
  ownKey: boolean;
  revoking: boolean;
  onConfirm: () => void;
  onClose: () => void;
}) {
  const whatStops =
    apiKey.kind === "SERVICE"
      ? settingsWording.text("revokeApiKeyModal.everyIntegrationUsingThisWorkspace")
      : settingsWording.text("revokeApiKeyModal.stopsAtOnceThisCannot", { whoseUse: whoseUse(apiKey, ownKey) });

  return (
    <Modal
      open
      onClose={onClose}
      title={`Revoke ${apiKey.name}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button
            variant="danger"
            loading={revoking}
            onClick={onConfirm}
          >
            Revoke key
          </Button>
        </>
      }
    >
      <p className="text-[13px] text-u-text2">{whatStops}</p>
    </Modal>
  );
}

function whoseUse(apiKey: ApiKey, ownKey: boolean): string {
  if (ownKey || !apiKey.ownerName) return settingsWording.text("revokeApiKeyModal.anythingUsingThisKey");
  return settingsWording.text("revokeApiKeyModal.anythingUsingSKey", { ownerName: apiKey.ownerName });
}
