import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { PageHeader } from "../../../components/layout/PageHeader";
import { Button, CardsSkeleton, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { useAuth } from "../../auth/AuthProvider";
import { STATUS_PILL } from "../../settings/components/ScopeChips";
import * as webhooksApi from "../api/webhooksApi";
import type { NewWebhookEndpoint, WebhookEndpoint } from "../api/types";
import { AddWebhookDialog } from "../components/AddWebhookDialog";
import { WebhookDeliveriesDialog } from "../components/WebhookDeliveriesDialog";
import { WebhookSecretDialog } from "../components/WebhookSecretDialog";
import { addedLineOf, lastLineOf } from "../lib/webhooks";

const DOCS_URL = "/api/v1/public/docs";

interface ShownSecret {
  url: string;
  secret: string;
}

/** Settings → Webhooks (`SettingsWebhooks.dc.html`). The secret is held in state only while its dialog is open. */
export function SettingsWebhooksPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const toast = useToast();
  const [adding, setAdding] = useState(false);
  const [shownSecret, setShownSecret] = useState<ShownSecret | null>(null);
  const [deliveriesOf, setDeliveriesOf] = useState<WebhookEndpoint | null>(null);
  const [deleting, setDeleting] = useState<WebhookEndpoint | null>(null);

  const endpoints = useQuery({
    queryKey: webhooksApi.WEBHOOKS_KEY,
    queryFn: ({ signal }) => webhooksApi.webhooks(signal),
  });
  const refresh = () => void queryClient.invalidateQueries({ queryKey: webhooksApi.WEBHOOKS_KEY });

  // Set here, not in onSuccess: the mutation returns only the endpoint, so its cache never holds the secret.
  const add = useMutation({
    mutationFn: async (endpoint: NewWebhookEndpoint) => {
      const added = await webhooksApi.addWebhook(endpoint);
      setShownSecret({ url: added.endpoint.url, secret: added.secret });
      return added.endpoint;
    },
    onSuccess: () => {
      setAdding(false);
      refresh();
    },
  });
  const test = useMutation({
    mutationFn: webhooksApi.sendTest,
    onSuccess: () => toast("Test event sent. It appears under Deliveries within a minute."),
    onError: (error) => toast.error(messageFor(error)),
  });
  const turnOn = useMutation({
    mutationFn: webhooksApi.turnOn,
    onSuccess: refresh,
    onError: (error) => toast.error(messageFor(error)),
  });
  const remove = useMutation({
    mutationFn: (endpoint: WebhookEndpoint) => webhooksApi.deleteWebhook(endpoint.id),
    onSuccess: () => {
      setDeleting(null);
      refresh();
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const handleOpenAdd = () => {
    add.reset();
    setAdding(true);
  };

  const rows = endpoints.data ?? [];
  const switchedOff = rows.find((endpoint) => endpoint.status === "DISABLED");
  const addButton = (
    <Button size="sm" onClick={handleOpenAdd} className="whitespace-nowrap">
      <Icon d={ICONS.plus} size={15} />
      Add endpoint
    </Button>
  );

  return (
    <>
      <PageHeader
        title="Webhooks"
        subtitle="Tell your ATS, HRIS or automation tool when something happens on a position: an executive's status changes, a company moves stage, a position opens. Uncava posts a signed JSON message to each address you add here."
        action={endpoints.isSuccess && rows.length > 0 ? addButton : undefined}
      />

      {switchedOff && (
        <div
          role="status"
          className="mb-3.5 flex gap-2.5 rounded-lg border border-u-offlimits bg-u-offlimits-tint px-3 py-2.5 text-note text-u-text2"
        >
          <Icon d={ICONS.warning} size={16} className="mt-px flex-none text-u-offlimits" />
          <span className="[overflow-wrap:anywhere]">
            <b className="text-u-text">{switchedOff.url} was switched off.</b>{" "}
            {switchedOff.consecutiveFailures > 0
              ? `Its last ${switchedOff.consecutiveFailures} deliveries failed, so Uncava stopped sending to it. Fix the address, then turn it back on.`
              : "Uncava sends it nothing until it is turned back on."}
          </span>
        </div>
      )}

      {endpoints.isError ? (
        <p className="text-body text-u-text3">{messageFor(endpoints.error)}</p>
      ) : endpoints.isPending ? (
        <CardsSkeleton />
      ) : rows.length === 0 ? (
        <div className="rounded-u-card border border-dashed border-u-border-strong bg-u-raised px-6 py-8 text-center">
          <span className="mx-auto mb-3 grid size-10 place-items-center rounded-u-card bg-u-accent-tint text-u-accent">
            <Icon d={ICONS.webhook} size={18} />
          </span>
          <div className="text-body font-semibold">No webhooks yet</div>
          <div className="mx-auto mt-1.5 max-w-[440px] font-mono text-note text-u-text3">
            Add an HTTPS address and choose what it hears about. Uncava tells it within a minute of each change, made
            on screen, through a key or by an AI app.
          </div>
          <div className="mt-4 flex flex-wrap items-center justify-center gap-3.5">
            {addButton}
            <a href={DOCS_URL} target="_blank" rel="noreferrer" className="text-note font-medium text-u-accent">
              Read the webhook docs ↗
            </a>
          </div>
        </div>
      ) : (
        <ul className="divide-y divide-u-border rounded-u-card border border-u-border bg-u-raised px-4 py-1">
          {rows.map((endpoint) => {
            const off = endpoint.status === "DISABLED";
            return (
              <li key={endpoint.id} className="py-3.5">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="min-w-0 truncate font-mono text-body font-medium text-u-text">{endpoint.url}</span>
                  <span
                    className={cn(
                      STATUS_PILL,
                      off ? "bg-u-offlimits-tint text-u-offlimits" : "bg-u-direct-tint text-u-direct",
                    )}
                  >
                    {off ? "Switched off" : "Active"}
                  </span>
                  <span className="ms-auto flex flex-wrap items-center gap-0.5">
                    <RowAction label="Deliveries" onClick={() => setDeliveriesOf(endpoint)} />
                    <RowAction
                      label="Send test event"
                      onClick={() => test.mutate(endpoint.id)}
                      disabled={test.isPending}
                    />
                    {off && (
                      <RowAction
                        label="Turn on"
                        tone="accent"
                        onClick={() => turnOn.mutate(endpoint.id)}
                        disabled={turnOn.isPending}
                      />
                    )}
                    <RowAction label="Delete" tone="danger" onClick={() => setDeleting(endpoint)} />
                  </span>
                </div>
                <div className="mt-1 font-mono text-meta text-u-text3">{addedLineOf(endpoint)}</div>
                <div className="mt-1 font-mono text-meta text-u-text3">{lastLineOf(endpoint)}</div>
                <div className="mt-2 flex flex-wrap gap-1.5">
                  {endpoint.events.map((event) => (
                    <code key={event} className="rounded bg-u-surface px-1.5 py-0.5 font-mono text-meta text-u-text2">
                      {event}
                    </code>
                  ))}
                </div>
              </li>
            );
          })}
        </ul>
      )}

      <p className="mx-0.5 mt-3 max-w-[620px] font-mono text-meta text-u-text3">
        A message names what changed and who changed it — never a note, a document, a task or a contact. Check its{" "}
        <code>webhook-signature</code> header with the endpoint's signing secret before trusting it.{" "}
        <a href={DOCS_URL} target="_blank" rel="noreferrer" className="text-u-accent">
          Webhook docs ↗
        </a>
      </p>

      {adding && (
        <AddWebhookDialog
          workspaceName={user?.workspace?.name ?? "the workspace"}
          adding={add.isPending}
          error={add.error}
          onAdd={(endpoint) => add.mutate(endpoint)}
          onClose={() => setAdding(false)}
        />
      )}
      {shownSecret && (
        <WebhookSecretDialog url={shownSecret.url} secret={shownSecret.secret} onDone={() => setShownSecret(null)} />
      )}
      {deliveriesOf && <WebhookDeliveriesDialog endpoint={deliveriesOf} onClose={() => setDeliveriesOf(null)} />}
      <ConfirmDialog
        open={deleting != null}
        title="Delete this endpoint?"
        confirmLabel="Delete endpoint"
        pending={remove.isPending}
        onConfirm={() => deleting && remove.mutate(deleting)}
        onClose={() => setDeleting(null)}
      >
        <span className="[overflow-wrap:anywhere]">
          Uncava stops telling {deleting?.url} anything, and drops the deliveries still waiting to be retried.
        </span>
      </ConfirmDialog>
    </>
  );
}

function RowAction({
  label,
  onClick,
  disabled = false,
  tone = "plain",
}: {
  label: string;
  onClick: () => void;
  disabled?: boolean;
  tone?: "plain" | "accent" | "danger";
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      className={cn(
        "rounded-u-control px-2 py-1 text-note font-medium",
        tone === "danger" && "text-u-offlimits hover:bg-u-offlimits-tint",
        tone === "accent" && "text-u-accent hover:bg-u-accent-tint",
        tone === "plain" && "text-u-text2 hover:bg-u-surface hover:text-u-text",
      )}
    >
      {label}
    </button>
  );
}
