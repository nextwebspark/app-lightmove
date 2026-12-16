import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import * as assistantApi from "../api/assistantApi";
import type { AssistantTurn } from "../api/types";
import { AssistantTurnView } from "./AssistantTurnView";

vi.mock("../api/assistantApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/assistantApi")>()),
  confirmChanges: vi.fn(),
}));
vi.mock("../../workspace/lib/usePipelineCatalog", () => ({
  usePipelineCatalog: () => ({ catalog: { stages: [] }, isLoaded: true }),
}));

const TURN: AssistantTurn = {
  id: "t1",
  threadId: "th1",
  question: "Shortlist ACWA Power",
  answer: "I have proposed one change below.",
  steps: [],
  proposal: null,
  proposalAccepted: null,
  proposedChanges: [
    { capability: "companies.move_stage", targetId: "c1", targetName: "ACWA Power", value: "shortlisted",
      summary: "Move ACWA Power to Shortlisted" },
  ],
  changesApplied: null,
  handoffs: [],
  createdAt: "2026-11-28T09:00:00Z",
};

function renderTurn() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const invalidate = vi.spyOn(queryClient, "invalidateQueries");
  render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <ToastProvider>
          <AssistantTurnView turn={TURN} projectId="p1" />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
  return invalidate;
}

describe("AssistantTurnView's proposed changes", () => {
  beforeEach(() => vi.resetAllMocks());

  it("confirms the ticked changes and shows what was made until the thread is read again", async () => {
    vi.mocked(assistantApi.confirmChanges).mockResolvedValue({
      complete: true,
      results: [{ index: 0, applied: true, refusedCode: null }],
    });
    renderTurn();

    await userEvent.click(screen.getByRole("button", { name: "Confirm" }));

    expect(assistantApi.confirmChanges).toHaveBeenCalledWith("t1", [{ index: 0 }]);
    expect(await screen.findByRole("region", { name: "Changes made" })).toHaveTextContent("1 change made");
  });

  it("reads the stored outcome back when the changes were confirmed from another tab, and shows no error", async () => {
    vi.mocked(assistantApi.confirmChanges).mockRejectedValue(
      new ApiRequestError({ code: "ASSISTANT_CHANGES_ALREADY_CONFIRMED", detail: "", status: 409, correlationId: "c" }),
    );
    const invalidate = renderTurn();

    await userEvent.click(screen.getByRole("button", { name: "Confirm" }));

    await waitFor(() =>
      expect(invalidate).toHaveBeenCalledWith({ queryKey: assistantApi.ASSISTANT_THREAD_KEY("th1") }),
    );
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});
