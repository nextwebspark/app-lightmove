import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { aUser, aWorkspace } from "../../../test/fixtures/user";
import * as webhooksApi from "../api/webhooksApi";
import type { WebhookEndpoint } from "../api/types";
import { SettingsWebhooksPage } from "./SettingsWebhooksPage";

vi.mock("../api/webhooksApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/webhooksApi")>()),
  webhooks: vi.fn(),
  addWebhook: vi.fn(),
  turnOn: vi.fn(),
  deleteWebhook: vi.fn(),
  sendTest: vi.fn(),
  deliveries: vi.fn(),
  sendAgain: vi.fn(),
}));

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: aUser({ workspace: aWorkspace({ name: "Al-Futtaim", roles: ["ADMIN"] }) }) }),
}));

const SECRET = "whsec_kR2v8XyQ9bN4mTc8LwZp1sHe6uJfA3dG";

function anEndpoint(overrides: Partial<WebhookEndpoint> = {}): WebhookEndpoint {
  return {
    id: "w1",
    url: "https://hooks.successfactors.example/uncava",
    events: ["candidate.status_changed", "candidate.added"],
    status: "ACTIVE",
    consecutiveFailures: 0,
    createdBy: "u1",
    createdByName: "Yara Haddad",
    createdAt: "2026-10-02T09:00:00Z",
    lastDeliveryStatus: "DELIVERED",
    lastStatusCode: 200,
    lastError: null,
    lastDeliveryAt: new Date(Date.now() - 4 * 60_000).toISOString(),
    ...overrides,
  };
}

function renderPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <ToastProvider>
          <SettingsWebhooksPage />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
  return queryClient;
}

describe("SettingsWebhooksPage", () => {
  beforeEach(() => vi.resetAllMocks());

  it("lists each endpoint with how its last delivery went, and says which one was switched off", async () => {
    vi.mocked(webhooksApi.webhooks).mockResolvedValue([
      anEndpoint(),
      anEndpoint({
        id: "w2",
        url: "https://ops.alfuttaim.example/webhooks/uncava",
        status: "DISABLED",
        consecutiveFailures: 20,
        lastDeliveryStatus: "PENDING",
        lastStatusCode: null,
        lastError: "TIMEOUT",
      }),
    ]);
    renderPage();

    expect(await screen.findByText("Delivered 4 minutes ago · 200 OK")).toBeInTheDocument();
    expect(screen.getAllByText("Added by Yara Haddad on 02 Oct 2026 · 2 events")).toHaveLength(2);
    expect(screen.getByText("Last 20 deliveries failed · timed out after 10 seconds")).toBeInTheDocument();
    expect(screen.getByRole("status")).toHaveTextContent("https://ops.alfuttaim.example/webhooks/uncava was switched off.");
    expect(screen.getAllByRole("button", { name: "Turn on" })).toHaveLength(1);
  });

  it("adds an endpoint, refuses an address that is not https, and shows the secret once", async () => {
    vi.mocked(webhooksApi.webhooks).mockResolvedValue([]);
    vi.mocked(webhooksApi.addWebhook).mockResolvedValue({ endpoint: anEndpoint(), secret: SECRET });
    const queryClient = renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Add endpoint" }));
    const dialog = screen.getByRole("dialog");
    const address = within(dialog).getByPlaceholderText("https://hooks.example.com/uncava");
    await userEvent.type(address, "http://hooks.example.com/in");
    expect(within(dialog).getByText("Enter an https:// address on the public internet.")).toBeInTheDocument();
    expect(within(dialog).getByRole("button", { name: "Add endpoint" })).toBeDisabled();

    await userEvent.clear(address);
    await userEvent.type(address, "https://hooks.example.com/in");
    await userEvent.click(within(dialog).getByRole("checkbox", { name: /^position\.created/ }));
    await userEvent.click(within(dialog).getByRole("button", { name: "Add endpoint" }));

    expect(webhooksApi.addWebhook).toHaveBeenCalledWith({
      url: "https://hooks.example.com/in",
      events: ["candidate.status_changed", "company.stage_changed", "position.created"],
    });
    expect(await screen.findByLabelText("Signing secret")).toHaveTextContent(SECRET);
    expect(JSON.stringify(queryClient.getQueryCache().getAll().map((query) => query.state.data))).not.toContain(SECRET);
    await userEvent.click(screen.getByRole("button", { name: "I've copied it" }));
    await waitFor(() => expect(screen.queryByLabelText("Signing secret")).not.toBeInTheDocument());
  });

  it("lists an endpoint's deliveries and sends a failed one again", async () => {
    vi.mocked(webhooksApi.webhooks).mockResolvedValue([anEndpoint()]);
    vi.mocked(webhooksApi.deliveries).mockResolvedValue([
      {
        id: "d1",
        eventId: "e1",
        eventType: "candidate.status_changed",
        status: "FAILED",
        attempts: 7,
        lastStatusCode: 503,
        lastError: "HTTP 503",
        createdAt: new Date(Date.now() - 12 * 60_000).toISOString(),
        deliveredAt: null,
      },
    ]);
    vi.mocked(webhooksApi.sendAgain).mockResolvedValue(undefined);
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Deliveries" }));
    expect(await screen.findByText("12 minutes ago · 7 tries · 503 Service Unavailable")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Send again" }));
    expect(webhooksApi.sendAgain).toHaveBeenCalledWith("w1", "d1");
  });

  it("says a refused read is refused, not that there are no webhooks", async () => {
    vi.mocked(webhooksApi.webhooks).mockRejectedValue(new Error("offline"));
    renderPage();

    await waitFor(() => expect(webhooksApi.webhooks).toHaveBeenCalled());
    expect(await screen.findByText(/.+/, { selector: "p.text-u-text3" })).toBeInTheDocument();
    expect(screen.queryByText("No webhooks yet")).not.toBeInTheDocument();
  });
});
