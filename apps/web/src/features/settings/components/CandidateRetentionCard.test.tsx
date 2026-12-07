import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import * as dataRetentionApi from "../api/dataRetentionApi";
import type { CandidateRetention } from "../api/dataRetentionApi";
import { CandidateRetentionCard } from "./CandidateRetentionCard";

vi.mock("../api/dataRetentionApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/dataRetentionApi")>()),
  getRetentionDue: vi.fn(),
  getSuppressions: vi.fn(),
}));

const SAVED: CandidateRetention = {
  months: 24,
  chosen: false,
  defaultMonths: 24,
  options: [12, 24, 36, 60],
  neverContactedMonths: null,
  neverContactedAutoErase: false,
  consentClocks: false,
};

function renderCard(saved: CandidateRetention) {
  return render(
    <MemoryRouter>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <CandidateRetentionCard saved={saved} />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("CandidateRetentionCard", () => {
  beforeEach(() => {
    vi.mocked(dataRetentionApi.getRetentionDue).mockResolvedValue({ months: 24, cutoff: null, total: 0, people: [] });
    vi.mocked(dataRetentionApi.getSuppressions).mockResolvedValue([]);
  });

  it("says each person's consent sets their clock in consent mode, not the period (#1475)", async () => {
    renderCard({ ...SAVED, consentClocks: true });

    expect(
      screen.getByText("In consent mode each person's consent sets their clock, not this period."),
    ).toBeInTheDocument();
    expect(await screen.findByText("Nobody is due.")).toBeInTheDocument();
  });

  it("says nobody is deleted without review while the workspace only sends notices", async () => {
    renderCard(SAVED);

    expect(screen.getByText("Nobody is deleted without your review.")).toBeInTheDocument();
    expect(screen.queryByText(/In consent mode/)).not.toBeInTheDocument();
    expect(await screen.findByText("No entries")).toBeInTheDocument();
  });
});
