import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { restoreSession } from "../../../lib/apiClient";
import { aUser } from "../../../test/fixtures/user";
import { AuthProvider, useAuth } from "../AuthProvider";
import * as authApi from "../api/authApi";
import { DpaUpdateSheet } from "./DpaUpdateSheet";

vi.mock("../api/authApi");
vi.mock("../../../lib/apiClient", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../lib/apiClient")>()),
  restoreSession: vi.fn(),
}));

const DPA = { version: "2026-12-01", url: "https://uncava.com/dpa" };

/**
 * Login.dc.html `screen=updated-dpa` (#1332): an admin of a workspace that has not accepted the current agreement is
 * asked before anything else, the tick naming the version shown; the server asks nobody else.
 */
describe("DpaUpdateSheet", () => {
  const renderAt = (path: string) =>
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <MemoryRouter initialEntries={[path]}>
          <AuthProvider>
            <SignedInAs />
            <DpaUpdateSheet />
          </AuthProvider>
        </MemoryRouter>
      </QueryClientProvider>,
    );

  /** Settles the session restore, so a missing sheet is a decision and not a render that came too early. */
  function SignedInAs() {
    const { user } = useAuth();
    return <p>{user ? `Signed in as ${user.email}` : "Signed out"}</p>;
  }

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("access-token");
  });

  it("covers the app until the admin ticks, and sends the version it showed", async () => {
    vi.mocked(authApi.me).mockResolvedValue(aUser({ dpaUpdate: DPA }));
    vi.mocked(authApi.acceptDpa).mockResolvedValue(aUser({ dpaUpdate: null }));
    const user = userEvent.setup();
    renderAt("/");

    expect(await screen.findByRole("dialog", { name: "Accept the Data Processing Agreement" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Read the Data Processing Agreement/ })).toHaveAttribute("href", DPA.url);
    await user.click(screen.getByRole("button", { name: "Accept and continue" }));
    expect(await screen.findByText("Tick the box to accept the Data Processing Agreement.")).toBeInTheDocument();
    expect(authApi.acceptDpa).not.toHaveBeenCalled();

    await user.click(screen.getByRole("checkbox", { name: /I accept the Data Processing Agreement/ }));
    await user.click(screen.getByRole("button", { name: "Accept and continue" }));

    await waitFor(() => expect(authApi.acceptDpa).toHaveBeenCalledWith("2026-12-01"));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("asks nothing of someone the server asks nothing of", async () => {
    vi.mocked(authApi.me).mockResolvedValue(aUser());
    renderAt("/");

    expect(await screen.findByText("Signed in as alok@nextwebspark.com")).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("waits for the terms sheet first, and leaves a page that is not the app uncovered", async () => {
    vi.mocked(authApi.me).mockResolvedValue(aUser({ dpaUpdate: DPA, termsUpdateRequired: true }));
    const { unmount } = renderAt("/");
    expect(await screen.findByText("Signed in as alok@nextwebspark.com")).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    unmount();

    vi.mocked(authApi.me).mockResolvedValue(aUser({ dpaUpdate: DPA }));
    renderAt("/book/yara");
    expect(await screen.findByText("Signed in as alok@nextwebspark.com")).toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });
});
