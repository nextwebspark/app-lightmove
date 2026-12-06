import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Modal, useToast } from "../../../components/ui";
import { copyText } from "../../../lib/clipboard";
import { webhooksWording } from "../wording";

/** The one time an endpoint's signing secret is shown; only its own button closes it. */
export function WebhookSecretDialog({ url, secret, onDone }: { url: string; secret: string; onDone: () => void }) {
  const toast = useToast();

  const handleCopy = async () => {
    toast((await copyText(secret))
      ? webhooksWording.text("webhookSecretDialog.secretCopiedToast")
      : webhooksWording.text("webhookSecretDialog.couldntCopySelectItAndToast"));
  };

  return (
    <Modal
      open
      onClose={onDone}
      dismissible={false}
      title="Copy the signing secret"
      className="md:w-[520px]"
      footer={<Button onClick={onDone}>I've copied it</Button>}
    >
      <p className="mb-4 text-body text-u-text2 [overflow-wrap:anywhere]">
        {webhooksWording.text("webhookSecretDialog.uncavaSignsEveryMessageTo", {
          url,
        })}
      </p>
      <div className="flex gap-2">
        <code
          aria-label="Signing secret"
          className="min-w-0 flex-1 rounded-u-control border border-u-border-strong bg-u-raised px-3 py-2.5 font-mono text-note font-medium text-u-text [overflow-wrap:anywhere]"
        >
          {secret}
        </code>
        <button
          type="button"
          onClick={handleCopy}
          className="flex flex-none items-center gap-1.5 self-start rounded-u-control border border-u-border-strong bg-u-surface px-3 py-2 text-note font-medium text-u-text2 hover:text-u-text"
        >
          <Icon d={ICONS.copy} size={14} />
          Copy
        </button>
      </div>
      <div className="mt-3 flex gap-2.5 rounded-lg border border-u-signal bg-u-signal-tint px-3 py-2.5 text-note text-u-text2">
        <Icon d={ICONS.warning} size={16} className="mt-px flex-none text-u-signal" />
        <span>
          <b className="text-u-text">You won't see this secret again.</b> If it is lost, delete the endpoint and add it
          again.
        </span>
      </div>
    </Modal>
  );
}
