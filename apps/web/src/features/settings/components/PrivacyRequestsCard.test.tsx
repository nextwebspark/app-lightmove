import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import * as privacyRequestsApi from "../api/privacyRequestsApi";
import type { PrivacyRequest } from "../api/privacyRequestsApi";
import { PrivacyRequestsCard } from "./PrivacyRequestsCard";

vi.mock("../api/privacyRequestsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/privacyRequestsApi")>()),
  getPrivacyRequests: vi.fn(),
  markPrivacyRequestAnswered: vi.fn(),
}));

const OVERDUE: PrivacyRequest = {
  id: "r1",
  personId: "p1",
  personName: "Lina Farouk",
  right: "copy",
  source: "privacy_page",
  loggedByName: null,
  reference: null,
  receivedOn: "2026-11-08",
  dueOn: "2026-12-08",
};

function renderCard(route = "/settings/data") {
  return render(
    <MemoryRouter initialEntries={[route]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <PrivacyRequestsCard />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("PrivacyRequestsCard", () => {
  beforeEach(() => {
    vi.mocked(privacyRequestsApi.getPrivacyRequests).mockResolvedValue({ requests: [OVERDUE], today: "2026-12-10" });
    vi.mocked(privacyRequestsApi.markPrivacyRequestAnswered).mockResolvedValue(undefined);
  });

  it("counts the open requests and flags the overdue ones", async () => {
    renderCard();

    expect(await screen.findByText("1 overdue")).toBeInTheDocument();
    expect(screen.getByText(/^1 open · the next is due /)).toBeInTheDocument();
  });

  it("lists them in the drawer, where one can be marked answered", async () => {
    renderCard("/settings/data?list=requests");

    const list = await screen.findByRole("list", { name: "Open privacy requests" });
    expect(within(list).getByText("Lina Farouk")).toBeInTheDocument();
    expect(within(list).getByText("Overdue by 2 days")).toBeInTheDocument();
    expect(within(list).getByText("A copy of their data")).toBeInTheDocument();
    expect(within(list).getByRole("link", { name: "Open" })).toHaveAttribute("href", "/candidates?person=p1");

    await userEvent.click(within(list).getByRole("button", { name: "Mark answered" }));
    expect(privacyRequestsApi.markPrivacyRequestAnswered).toHaveBeenCalledWith("r1");
  });

  it("says nothing is open once everything is answered", async () => {
    vi.mocked(privacyRequestsApi.getPrivacyRequests).mockResolvedValue({ requests: [], today: "2026-12-10" });
    renderCard("/settings/data?list=requests");

    expect(await screen.findByText("No open requests")).toBeInTheDocument();
    expect(screen.getByText("No open requests.")).toBeInTheDocument();
  });

  it("shows a refused read rather than an empty list", async () => {
    vi.mocked(privacyRequestsApi.getPrivacyRequests).mockRejectedValue(new Error("boom"));
    renderCard();

    await screen.findByRole("button", { name: "Review" });
    expect(screen.queryByText("No open requests.")).not.toBeInTheDocument();
  });
});
