import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, LinesSkeleton, Modal, useToast } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import * as webhooksApi from "../api/webhooksApi";
import type { WebhookEndpoint } from "../api/types";
import { deliveryLineOf } from "../lib/webhooks";
import { webhooksWording } from "../wording";

/** An endpoint's last 30 days of deliveries; a failed one can be sent again, keeping its event's id. */
export function WebhookDeliveriesDialog({ endpoint, onClose }: { endpoint: WebhookEndpoint; onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const deliveries = useQuery({
    queryKey: webhooksApi.deliveriesKey(endpoint.id),
    queryFn: ({ signal }) => webhooksApi.deliveries(endpoint.id, signal),
  });
  const sendAgain = useMutation({
    mutationFn: (deliveryId: string) => webhooksApi.sendAgain(endpoint.id, deliveryId),
    onSuccess: () => {
      toast(webhooksWording.text("webhookDeliveriesDialog.sentAgainItAppearsHereToast"));
      void queryClient.invalidateQueries({ queryKey: webhooksApi.deliveriesKey(endpoint.id) });
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const rows = deliveries.data ?? [];

  return (
    <Modal
      open
      onClose={onClose}
      title="Deliveries"
      subtitle={<span className="font-mono [overflow-wrap:anywhere]">
        {webhooksWording.text("webhookDeliveriesDialog.theLastThirtyDays", {
          url: endpoint.url,
        })}
      </span>}
      className="md:w-[640px]"
      footer={
        <Button variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      {deliveries.isError ? (
        <p className="text-body text-u-text3">{messageFor(deliveries.error)}</p>
      ) : deliveries.isPending ? (
        <LinesSkeleton lines={4} />
      ) : rows.length === 0 ? (
        <p className="font-mono text-note text-u-text3">
          {webhooksWording.text("webhookDeliveriesDialog.nothingSentInTheLast")}
        </p>
      ) : (
        <ul className="divide-y divide-u-border rounded-lg border border-u-border bg-u-raised px-3">
          {rows.map((delivery) => {
            const failed = delivery.status === "FAILED";
            return (
              <li key={delivery.id} className="flex items-start gap-2.5 py-2.5">
                <span
                  aria-hidden
                  className={cn(
                    "mt-[5px] size-2 flex-none rounded-full",
                    delivery.status === "DELIVERED" ? "bg-u-direct" : failed ? "bg-u-offlimits" : "bg-u-signal",
                  )}
                />
                <span className="min-w-0 flex-1">
                  <code className="font-mono text-note font-medium text-u-text">{delivery.eventType}</code>
                  <span className="mt-0.5 block font-mono text-meta text-u-text3">
                    {deliveryLineOf(delivery)}
                  </span>
                </span>
                {failed && (
                  <button
                    type="button"
                    onClick={() => sendAgain.mutate(delivery.id)}
                    disabled={sendAgain.isPending}
                    className="flex-none rounded-u-control px-2 py-1 text-note font-medium text-u-accent hover:bg-u-accent-tint"
                  >
                    Send again
                  </button>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </Modal>
  );
}
