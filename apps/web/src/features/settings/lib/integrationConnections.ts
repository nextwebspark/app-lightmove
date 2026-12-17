import type { IntegrationProvider } from "../api/types";
import { settingsWording } from "../wording";
import { INTEGRATION_PROVIDERS } from "./integrationProviders";

/** "6 mailboxes connected through this app." — Zoom connects accounts, not mailboxes. */
export function connectionsLine(provider: IntegrationProvider, count: number): string {
  return settingsWording.text("integrationConnections.accountsConnectedThroughThisApp", {
    accounts: accountsOf(provider, count),
  });
}

/** "6 mailboxes are connected through your app.", the return dialog's. */
export function connectionsThroughYourApp(provider: IntegrationProvider, count: number): string {
  const accounts = accountsOf(provider, count);
  return count === 1
    ? settingsWording.text("integrationConnections.oneAccountIsConnectedThroughYourApp", { accounts })
    : settingsWording.text("integrationConnections.accountsAreConnectedThroughYourApp", { accounts });
}

/** "6 mailboxes", "1 Zoom account": a count with its noun. */
export function accountsOf(provider: IntegrationProvider, count: number): string {
  const { account, accounts } = INTEGRATION_PROVIDERS[provider];
  return `${count} ${count === 1 ? account : accounts}`;
}
