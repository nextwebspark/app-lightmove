import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui";
import * as migrationApi from "../api/migrationApi";
import { mappingFixture, migration } from "./migrationFixtures";
import MigrationPage from "./MigrationPage";

vi.mock("../api/migrationApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/migrationApi")>()),
  listMigrations: vi.fn(),
  getMigration: vi.fn(),
  listFirms: vi.fn(),
  createMigration: vi.fn(),
  startUpload: vi.fn(),
  sendPart: vi.fn(),
  finishUpload: vi.fn(),
  getMapping: vi.fn(),
  decideMapping: vi.fn(),
}));

const renderPage = () =>
  render(
    <MemoryRouter initialEntries={["/platform/migrations/m12"]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <Routes>
            <Route path="/platform/migrations/:migrationId" element={<MigrationPage />} />
          </Routes>
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );

describe("One migration", () => {
  beforeEach(() => vi.resetAllMocks());

  it("opens on Map once the export has passed; Check still shows what it holds; the steps not built yet stay quiet",
    async () => {
      vi.mocked(migrationApi.getMigration).mockResolvedValue(migration());
      vi.mocked(migrationApi.getMapping).mockResolvedValue(mappingFixture());
      renderPage();

      expect(await screen.findByRole("tablist", { name: "Mapping" })).toBeInTheDocument();
      expect(screen.getByText("Meridian Search Partners · Bullhorn")).toBeInTheDocument();
      expect(screen.getByText("Meridian Search Partners (sandbox)")).toBeInTheDocument();
      const steps = screen.getByRole("list", { name: "Migration steps" });
      expect(within(steps).getByRole("button", { name: /Map/ })).toHaveAttribute("aria-current", "step");
      expect(within(steps).getByRole("button", { name: /Dry run/ })).toBeDisabled();
      expect(within(steps).getByRole("button", { name: /Go live/ })).toBeDisabled();

      fireEvent.click(within(steps).getByRole("button", { name: /Check/ }));
      expect(screen.getByText(/No problems\. Every record matches the format/)).toBeInTheDocument();
      expect(screen.getByText("18,233")).toBeInTheDocument();
      expect(screen.getByText("People")).toBeInTheDocument();
    });

  it("lists a bundle's problems by place and code, and counts the ones not listed", async () => {
    vi.mocked(migrationApi.getMigration).mockResolvedValue(migration({
      bundleState: "PROBLEMS",
      report: {
        source: "BULLHORN",
        recordCounts: { note: 402117 },
        problems: [
          { file: "note.jsonl", line: 88213, recordId: "4471209", code: "UNRESOLVED_REFERENCE", field: "person_id" },
          { file: "person.jsonl", line: 6118, recordId: "220871", code: "DUPLICATE_ID", field: "id" },
        ],
        problemCount: 1204,
      },
    }));
    renderPage();

    expect(await screen.findByText(/1,204 problems\. Nothing is loaded from a file with problems/)).toBeInTheDocument();
    const table = screen.getByRole("table", { name: "Problems" });
    expect(within(table).getByText("Points at no record in the bundle")).toBeInTheDocument();
    expect(within(table).getByText("88,213")).toBeInTheDocument();
    expect(within(table).getByText("The same id appears twice")).toBeInTheDocument();
    expect(screen.getByText(/Showing 2 of 1,204/)).toBeInTheDocument();
  });

  it("sends a chosen file in parts, then finishes and opens Check", async () => {
    const user = userEvent.setup();
    vi.mocked(migrationApi.getMigration).mockResolvedValue(
      migration({ bundleState: "NONE", bundleFileName: null, report: null }),
    );
    vi.mocked(migrationApi.startUpload).mockResolvedValue({ uploadId: "u1", partSizeBytes: 4, parts: 3 });
    vi.mocked(migrationApi.sendPart).mockRejectedValueOnce(new TypeError("Failed to fetch")).mockResolvedValue();
    vi.mocked(migrationApi.finishUpload).mockResolvedValue();
    renderPage();

    const input = await screen.findByLabelText("Choose the firm's export");
    await user.upload(input, new File(["0123456789"], "export.zip", { type: "application/zip" }));

    await waitFor(() => expect(migrationApi.finishUpload).toHaveBeenCalledWith("m12", "u1"));
    expect(migrationApi.startUpload).toHaveBeenCalledWith("m12", "export.zip", 10);
    const parts = vi.mocked(migrationApi.sendPart).mock.calls.map(([, , part, bytes]) => [part, bytes.size]);
    expect(parts).toEqual([[0, 4], [0, 4], [1, 4], [2, 2]]);
    expect(await screen.findByRole("list", { name: "Migration steps" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: /Upload/ }));
    expect(screen.getByText("Drop the firm's export here")).toBeInTheDocument();
  });
});
