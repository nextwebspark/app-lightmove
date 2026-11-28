import { Button, Modal } from "../../../components/ui";
import type { WebhookEndpoint } from "../api/types";

export function DeleteWebhookDialog({
  endpoint,
  deleting,
  onDelete,
  onClose,
}: {
  endpoint: WebhookEndpoint;
  deleting: boolean;
  onDelete: () => void;
  onClose: () => void;
}) {
  return (
    <Modal
      open
      onClose={onClose}
      title="Delete this endpoint?"
      className="md:w-[440px]"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button variant="danger" onClick={onDelete} loading={deleting}>
            Delete endpoint
          </Button>
        </>
      }
    >
      <p className="text-body text-u-text2 [overflow-wrap:anywhere]">
        Uncava stops telling {endpoint.url} anything, and drops the deliveries still waiting to be retried.
      </p>
    </Modal>
  );
}
