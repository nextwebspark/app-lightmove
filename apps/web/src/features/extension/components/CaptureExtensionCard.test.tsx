import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { ActiveSession, WorkspaceRole } from "../../auth/api/types";
import * as authApi from "../../auth/api/authApi";
import { CAPTURE_STORE_URL } from "../lib/captureExtension";
import { CaptureExtensionCard } from "./CaptureExtensionCard";

vi.mock("../../auth/api/authApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../auth/api/authApi")>()),
  listSessions: vi.fn(),
}));

let roles: WorkspaceRole[] = ["MEMBER"];
vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: { id: "u1", workspace: { roles } } }),
}));

const session = (deviceKind: ActiveSession["deviceKind"]): ActiveSession => ({
  id: `s-${deviceKind}`,
  device: deviceKind,
  deviceKind,
  ipAddress: null,
  lastActiveAt: "2026-12-18T09:00:00Z",
  current: deviceKind !== "EXTENSION",
});

/** Chrome with the extension installed (it answers the ping), or Chrome without it (nothing exposes a runtime). */
function inChrome({ installed }: { installed: boolean }) {
  const runtime = { sendMessage: (_id: string, _message: unknown, reply: (response?: { ok: boolean }) => void) => reply({ ok: true }) };
  (window as { chrome?: unknown }).chrome = installed ? { runtime } : {};
}

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <CaptureExtensionCard />
    </QueryClientProvider>,
  );
}

describe("CaptureExtensionCard", () => {
  beforeEach(() => {
    roles = ["MEMBER"];
    localStorage.clear();
    vi.mocked(authApi.listSessions).mockResolvedValue([session("DESKTOP")]);
  });
  afterEach(() => {
    delete (window as { chrome?: unknown }).chrome;
    vi.restoreAllMocks();
  });

  it("offers the store listing when the extension is not installed", async () => {
    inChrome({ installed: false });
    const open = vi.spyOn(window, "open").mockReturnValue(null);
    renderCard();

    fireEvent.click(await screen.findByRole("button", { name: /Add to Chrome/ }));
    expect(open).toHaveBeenCalledWith(CAPTURE_STORE_URL, "_blank", "noopener,noreferrer");
  });

  it("asks to connect an installed extension that holds no session", async () => {
    inChrome({ installed: true });
    const open = vi.spyOn(window, "open").mockReturnValue(null);
    renderCard();

    expect(await screen.findByRole("heading", { name: "Connect UNCAVA Capture" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Connect" }));
    expect(open).toHaveBeenCalledWith("/extension/connect", "_blank", "noopener");
  });

  it("draws nothing once the extension is connected", async () => {
    inChrome({ installed: true });
    vi.mocked(authApi.listSessions).mockResolvedValue([session("DESKTOP"), session("EXTENSION")]);
    renderCard();

    await waitFor(() => expect(authApi.listSessions).toHaveBeenCalled());
    await waitFor(() => expect(screen.queryByRole("region")).toBeNull());
    expect(screen.queryByText(/UNCAVA Capture/)).toBeNull();
  });

  it("stays away for a browser that cannot run it and for a pure client", async () => {
    renderCard();
    expect(screen.queryByText(/UNCAVA Capture/)).toBeNull();

    inChrome({ installed: false });
    roles = ["CLIENT"];
    renderCard();
    expect(screen.queryByText(/UNCAVA Capture/)).toBeNull();
  });

  it("keeps Not now for the next visit", async () => {
    inChrome({ installed: false });
    const first = renderCard();
    fireEvent.click(await screen.findByRole("button", { name: "Not now" }));
    expect(screen.queryByRole("button", { name: /Add to Chrome/ })).toBeNull();
    first.unmount();

    renderCard();
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(screen.queryByRole("button", { name: /Add to Chrome/ })).toBeNull();
  });
});
