import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, EmptyState } from "../../../components/ui";
import { providerLabel } from "../lib/mailboxState";
import type { MailboxConnect } from "../lib/useMailboxConnect";
import { MailboxProviderMark } from "./MailboxProviderMark";
import { outreachWording } from "../wording";

/** Where the Outreach page's conversation goes while there is nobody to open and no mailbox is connected: one way in. */
export function MailboxSetupCard({
  providers,
  connector,
}: {
  providers: readonly string[];
  connector: MailboxConnect;
}) {
  return (
    <EmptyState
      icon={<Icon d={ICONS.mail} size={22} />}
      title="Connect your mailbox"
      body={outreachWording.text("mailboxSetupCard.sendFromYourOwnEmail")}
    >
      <div className="flex w-full max-w-[280px] flex-col gap-2">
        {providers.map((provider) => (
          <Button
            key={provider}
            variant="secondary"
            size="md"
            className="w-full"
            loading={connector.connectingProvider === provider}
            disabled={connector.connectingProvider !== null}
            onClick={() => connector.connect(provider)}
          >
            <MailboxProviderMark provider={provider} />
            Connect {providerLabel(provider)}
          </Button>
        ))}
      </div>
      <p className="mt-4 max-w-[340px] text-meta text-u-text3">
        {outreachWording.text("mailboxSetupCard.uncavaOnlyReadsThreadsIt")}
      </p>
    </EmptyState>
  );
}
