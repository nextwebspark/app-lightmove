import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { aUser, aWorkspace } from "../../../test/fixtures/user";
import * as authApi from "../../auth/api/authApi";
import type { CompanySuggestion } from "../../strategy/api/types";
import * as workspaceApi from "../api/workspaceApi";
import { NewWorkspaceModal } from "./NewWorkspaceModal";

vi.mock("../../auth/api/authApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../auth/api/authApi")>()),
  searchOnboardingCompanies: vi.fn(),
  workspaceLegal: vi.fn().mockResolvedValue({ dpaVersion: null, dpaUrl: null }),
}));
vi.mock("../api/workspaceApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/workspaceApi")>()),
  createWorkspace: vi.fn(),
}));

const switchWorkspace = vi.fn();
const reload = vi.fn();
vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: aUser(), switchWorkspace, reload }),
}));

const meridian: CompanySuggestion = {
  apolloAccountId: "apollo-meridian",
  companyName: "Meridian Search Partners",
  industry: "staffing and recruiting",
  companyCity: "Dubai",
  companyCountry: "United Arab Emirates",
  website: "https://meridian.example",
  logoUrl: null,
  numEmployees: 30,
};

function Location() {
  const { pathname, search } = useLocation();
  return <span data-testid="location">{pathname + search}</span>;
}

/** Founded, switched into and opened; a refusal at either step keeps the dialog open. */
describe("NewWorkspaceModal", () => {
  const onClose = vi.fn();

  const renderModal = () =>
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <MemoryRouter initialEntries={["/settings/workspaces?create=1"]}>
          <NewWorkspaceModal onClose={onClose} />
          <Routes>
            <Route path="*" element={<Location />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    );

  const fillAndContinue = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.click(screen.getByRole("radio", { name: /Search firm/ }));
    await user.type(screen.getByPlaceholderText("e.g. Meridian Search Partners"), "Merid");
    await user.click(await screen.findByRole("button", { name: "Use this: Meridian Search Partners" }));
    await user.click(screen.getByRole("button", { name: "Continue" }));
  };

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(authApi.searchOnboardingCompanies).mockResolvedValue([meridian]);
    const created = aWorkspace({ id: "w2", name: "Meridian Search Partners" });
    vi.mocked(workspaceApi.createWorkspace).mockResolvedValue(aUser({ workspace: created }));
    switchWorkspace.mockResolvedValue(aUser({ workspace: created }));
  });

  // The switch remounts every screen: the dialog once kept ?create=1 and came back blank, ready to found a second one.
  it("creates the workspace, switches into it and opens it", async () => {
    const user = userEvent.setup();
    renderModal();

    await fillAndContinue(user);

    await waitFor(() =>
      expect(workspaceApi.createWorkspace).toHaveBeenCalledWith(
        expect.objectContaining({
          mode: "AGENCY",
          name: "Meridian Search Partners",
          apolloAccountId: "apollo-meridian",
        }),
      ),
    );
    await waitFor(() => expect(screen.getByTestId("location").textContent).toBe("/"));
    expect(switchWorkspace).toHaveBeenCalledWith("w2");
  });

  it("a refused create keeps the dialog open and switches nowhere", async () => {
    const { ApiRequestError } = await import("../../../lib/apiClient");
    vi.mocked(workspaceApi.createWorkspace).mockRejectedValueOnce(
      new ApiRequestError({ code: "INTERNAL_ERROR", detail: "boom", status: 500, correlationId: "c1" }),
    );
    const user = userEvent.setup();
    renderModal();

    await fillAndContinue(user);

    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(switchWorkspace).not.toHaveBeenCalled();
    expect(screen.getByTestId("location").textContent).toBe("/settings/workspaces?create=1");
  });

  it("a failed switch is retried without founding the workspace twice", async () => {
    const { ApiRequestError } = await import("../../../lib/apiClient");
    switchWorkspace.mockRejectedValueOnce(
      new ApiRequestError({ code: "REFRESH_TOKEN_INVALID", detail: "expired", status: 401, correlationId: "c1" }),
    );
    const user = userEvent.setup();
    renderModal();

    await fillAndContinue(user);

    // The workspace exists now, so the user is re-read to list it, and the dialog stays open.
    await waitFor(() => expect(reload).toHaveBeenCalledOnce());
    expect(screen.getByTestId("location").textContent).toBe("/settings/workspaces?create=1");

    await user.click(screen.getByRole("button", { name: "Continue" }));

    await waitFor(() => expect(screen.getByTestId("location").textContent).toBe("/"));
    expect(workspaceApi.createWorkspace).toHaveBeenCalledOnce();
    expect(switchWorkspace).toHaveBeenCalledTimes(2);
  });
});
