import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import * as projectsApi from "../../features/projects/api/projectsApi";
import type { Project } from "../../features/projects/api/types";
import * as strategyApi from "../../features/strategy/api/strategyApi";
import type { Strategy } from "../../features/strategy/api/types";
import { ToastProvider } from "../ui/Toast";
import { ProjectLayout } from "./ProjectLayout";

const viewer = vi.hoisted(() => ({ roles: ["ADMIN"] as string[] }));
vi.mock("../../features/auth/AuthProvider", () => ({
  useAuth: () => ({ user: { id: "u1", fullName: "Nadia Haddad", workspace: { roles: viewer.roles } } }),
}));
vi.mock("../../features/projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../features/projects/api/projectsApi")>()),
  projects: vi.fn(),
}));
vi.mock("../../features/strategy/api/strategyApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../features/strategy/api/strategyApi")>()),
  getStrategy: vi.fn(),
}));
vi.mock("../../features/triage/api/triageApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../features/triage/api/triageApi")>()),
  getTriageCounts: vi.fn().mockResolvedValue(undefined),
}));
// The shell's own drawing is covered elsewhere; what is decided here is whether it docks the assistant.
vi.mock("./AppShell", () => ({
  AppShell: ({ assistantProjectId }: { assistantProjectId?: string | null }) => (
    <output aria-label="Docked assistant">{assistantProjectId ?? "none"}</output>
  ),
}));

const project = {
  id: "p1",
  clientName: "ACWA Power",
  positionTitle: "CFO",
  team: [],
  archivedAt: null,
} as unknown as Project;

const renderLayout = (tab = "strategy") =>
  render(
    <MemoryRouter initialEntries={[`/projects/p1/${tab}`]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <Routes>
            <Route path="/projects/:projectId/*" element={<ProjectLayout />} />
          </Routes>
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );

const docked = () => screen.getByRole("status", { name: "Docked assistant" }).textContent;

describe("ProjectLayout — docking the assistant", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    viewer.roles = ["ADMIN"];
    vi.mocked(projectsApi.projects).mockResolvedValue([project]);
  });

  it("docks it on Strategy once the read says the assistant is offered", async () => {
    vi.mocked(strategyApi.getStrategy).mockResolvedValue({ assistantOffered: true } as Strategy);
    renderLayout();

    await waitFor(() => expect(docked()).toBe("p1"));
  });

  it("docks it while the read is on its way, and takes it away once the read says the switch is off", async () => {
    let answer: (strategy: Strategy) => void = () => {};
    vi.mocked(strategyApi.getStrategy).mockReturnValue(new Promise((resolve) => (answer = resolve)));
    renderLayout();

    await waitFor(() => expect(strategyApi.getStrategy).toHaveBeenCalledWith("p1"));
    expect(docked()).toBe("p1");

    answer({ assistantOffered: false } as Strategy);
    await waitFor(() => expect(docked()).toBe("none"));
  });

  it("never docks it for a client seat, and asks nothing to decide", async () => {
    viewer.roles = ["CLIENT"];
    renderLayout();

    await screen.findByRole("status", { name: "Docked assistant" });
    expect(docked()).toBe("none");
    expect(strategyApi.getStrategy).not.toHaveBeenCalled();
  });

  it("docks it on no other tab", async () => {
    renderLayout("reports");

    await screen.findByRole("status", { name: "Docked assistant" });
    expect(docked()).toBe("none");
    expect(strategyApi.getStrategy).not.toHaveBeenCalled();
  });
});
