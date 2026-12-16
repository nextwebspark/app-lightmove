import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui";
import { ApiRequestError } from "../../../../lib/apiClient";
import * as migrationApi from "../api/migrationApi";
import { migration } from "./migrationFixtures";
import MigrationPage from "./MigrationPage";
import MigrationsPage from "./MigrationsPage";

vi.mock("../api/migrationApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/migrationApi")>()),
  listMigrations: vi.fn(),
  getMigration: vi.fn(),
  listFirms: vi.fn(),
  createMigration: vi.fn(),
  startUpload: vi.fn(),
  sendPart: vi.fn(),
  finishUpload: vi.fn(),
}));


const renderAt = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <Routes>
            <Route path="/platform/migrations" element={<MigrationsPage />} />
            <Route path="/platform/migrations/:migrationId" element={<MigrationPage />} />
          </Routes>
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );

describe("Migrations", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(migrationApi.listMigrations).mockResolvedValue([
      migration(),
      migration({ id: "m11", ref: "M-0011", firmName: "Gulf Talent Partners", source: "INVENIAS", bundleState: "NONE",
        report: null, bundleFileName: null }),
    ]);
    vi.mocked(migrationApi.listFirms).mockResolvedValue([
      { id: "ws1", name: "Meridian Search Partners", slug: "meridian" },
      { id: "ws9", name: "Halden & Co", slug: "halden" },
    ]);
  });

  it("lists each firm's migration with where it is and what its export holds", async () => {
    renderAt("/platform/migrations");

    const table = await screen.findByRole("table", { name: "Migrations" });
    const [, meridian, gulf] = within(table).getAllByRole("row");
    expect(within(meridian).getByText("Meridian Search Partners")).toBeInTheDocument();
    expect(within(meridian).getByText("M-0012 · Full backup, Nov 2026")).toBeInTheDocument();
    expect(within(meridian).getByText("Bullhorn")).toBeInTheDocument();
    expect(within(meridian).getByText("Checked")).toBeInTheDocument();
    expect(within(meridian).getByText("18,233 people · 402,117 notes")).toBeInTheDocument();
    expect(within(gulf).getByText("Invenias")).toBeInTheDocument();
    expect(within(gulf).getByText("Waiting for the export")).toBeInTheDocument();
    expect(within(gulf).getByText("—")).toBeInTheDocument();
  });

  it("says so when there is none, and only once the list has loaded", async () => {
    vi.mocked(migrationApi.listMigrations).mockResolvedValue([]);
    renderAt("/platform/migrations");

    expect(await screen.findByText("No migrations yet")).toBeInTheDocument();
    expect(screen.queryByRole("table", { name: "Migrations" })).not.toBeInTheDocument();
  });

  it("a refused list is an error, never an empty console", async () => {
    vi.mocked(migrationApi.listMigrations).mockRejectedValue(
      new ApiRequestError({ code: "INTERNAL_ERROR", detail: "", status: 500, correlationId: "c" }),
    );
    renderAt("/platform/migrations");

    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.queryByText("No migrations yet")).not.toBeInTheDocument();
  });

  it("creates one for a firm picked from the workspaces, and opens it", async () => {
    const user = userEvent.setup();
    vi.mocked(migrationApi.createMigration).mockResolvedValue(migration({ id: "m13", bundleState: "NONE", report: null }));
    vi.mocked(migrationApi.getMigration).mockResolvedValue(migration({ id: "m13", bundleState: "NONE", report: null }));
    renderAt("/platform/migrations");

    await user.click(await screen.findByRole("button", { name: /New migration/ }));
    const dialog = await screen.findByRole("dialog", { name: "New migration" });
    const create = within(dialog).getByRole("button", { name: "Create" });
    expect(create).toBeDisabled();

    await user.click(within(dialog).getByPlaceholderText("Search workspaces…"));
    await user.click(await within(dialog).findByRole("option", { name: "Halden & Co" }));
    fireEvent.change(within(dialog).getByLabelText("Coming from"), { target: { value: "SPREADSHEET" } });
    await user.type(within(dialog).getByLabelText("Label"), "  Longlists workbook ");
    await user.click(create);

    await waitFor(() =>
      expect(migrationApi.createMigration).toHaveBeenCalledWith({
        firmWorkspaceId: "ws9",
        source: "SPREADSHEET",
        label: "Longlists workbook",
      }),
    );
    expect(await screen.findByRole("list", { name: "Migration steps" })).toBeInTheDocument();
  });
});
