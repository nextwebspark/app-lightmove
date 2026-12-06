import { useState } from "react";
import { Button, Field, FormError, Input, Modal } from "../../../components/ui";
import { CheckBox } from "../../../components/ui/FilterCheckRow";
import { ApiRequestError } from "../../../lib/apiClient";
import { messageFor } from "../../../lib/errorCodes";
import type { NewWebhookEndpoint, WebhookEventType } from "../api/types";
import { DEFAULT_EVENTS, isHttpsAddress, WEBHOOK_EVENTS } from "../lib/webhooks";
import { webhooksWording } from "../wording";

const URL_HINT = "An https:// address on the public internet. Uncava never follows a redirect from it.";
const URL_INVALID = "Enter an https:// address on the public internet.";

/** `SettingsWebhooks.dc.html`'s Add endpoint: an address and the events it hears about. */
export function AddWebhookDialog({
  workspaceName,
  adding,
  error,
  onAdd,
  onClose,
}: {
  workspaceName: string;
  adding: boolean;
  error: unknown;
  onAdd: (endpoint: NewWebhookEndpoint) => void;
  onClose: () => void;
}) {
  const [url, setUrl] = useState("");
  const [events, setEvents] = useState<WebhookEventType[]>([...DEFAULT_EVENTS]);
  const typed = url.trim();
  const urlBad = typed !== "" && !isHttpsAddress(typed);
  const blocked = typed === "" || urlBad || events.length === 0;
  const serverUrlError = error instanceof ApiRequestError ? error.fieldErrors.url : undefined;

  const handleToggle = (type: WebhookEventType) =>
    setEvents((current) => (current.includes(type) ? current.filter((held) => held !== type) : [...current, type]));

  const handleSubmit = () => {
    if (blocked) return;
    onAdd({ url: typed, events: WEBHOOK_EVENTS.map((event) => event.type).filter((type) => events.includes(type)) });
  };

  return (
    <Modal
      open
      onClose={onClose}
      title="Add webhook endpoint"
      className="md:w-[520px]"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button onClick={handleSubmit} disabled={blocked} loading={adding}>
            Add endpoint
          </Button>
        </>
      }
    >
      <form
        onSubmit={(event) => {
          event.preventDefault();
          handleSubmit();
        }}
      >
        <Field
          label="Address"
          error={urlBad ? URL_INVALID : serverUrlError}
          hint={urlBad || serverUrlError ? undefined : URL_HINT}
        >
          <Input
            value={url}
            onChange={(event) => setUrl(event.target.value)}
            placeholder="https://hooks.example.com/uncava"
            maxLength={2000}
            autoFocus
          />
        </Field>

        <div className="mb-4">
          <span className="type-micro-label mb-1.5 block font-mono text-u-text3">
            {webhooksWording.text("addWebhookDialog.whatItHearsAbout")}
          </span>
          <div className="divide-y divide-u-border rounded-lg border border-u-border bg-u-raised">
            {WEBHOOK_EVENTS.map((event) => {
              const checked = events.includes(event.type);
              return (
                <button
                  key={event.type}
                  type="button"
                  role="checkbox"
                  aria-checked={checked}
                  onClick={() => handleToggle(event.type)}
                  className="flex w-full items-start gap-2.5 px-3 py-2.5 text-start hover:bg-u-surface focus-visible:outline focus-visible:-outline-offset-2 focus-visible:outline-u-accent"
                >
                  <span className="mt-px">
                    <CheckBox checked={checked} />
                  </span>
                  <span className="min-w-0 flex-1">
                    <code className="font-mono text-note font-medium text-u-text">{event.type}</code>
                    <span className="mt-0.5 block font-mono text-meta text-u-text3">{event.note}</span>
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        <p className="rounded-lg border border-u-border bg-u-raised px-3 py-2.5 font-mono text-meta text-u-text3">
          {webhooksWording.text("addWebhookDialog.itHearsAboutEveryPosition", {
            workspaceName,
          })}
        </p>
        {error != null && !serverUrlError && (
          <div className="mt-3">
            <FormError message={messageFor(error)} />
          </div>
        )}
        <button type="submit" hidden />
      </form>
    </Modal>
  );
}
