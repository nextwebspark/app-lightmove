import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { ToastProvider } from "../../../components/ui";
import type { CandidateRetention } from "../api/dataRetentionApi";
import { CandidateRetentionCard } from "./CandidateRetentionCard";

const SAVED: CandidateRetention = {
  months: 24,
  chosen: false,
  defaultMonths: 24,
  options: [12, 24, 36, 60],
  neverContactedMonths: null,
  consentClocks: false,
};

function renderCard(saved: CandidateRetention) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <CandidateRetentionCard saved={saved} />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe("CandidateRetentionCard", () => {
  it("lists each consent standing's clock in consent mode (#1475)", () => {
    renderCard({ ...SAVED, consentClocks: true });

    const clocks = screen.getByRole("group", { name: "Consent clocks" });
    expect(clocks).toHaveTextContent("No consent");
    expect(clocks).toHaveTextContent("6 months after their last activity");
    expect(clocks).toHaveTextContent("While the position is open, then 12 months after it closes");
    expect(clocks).toHaveTextContent("3 months from the request, answered or not");
  });

  it("draws no clocks while the workspace only sends notices", () => {
    renderCard(SAVED);

    expect(screen.queryByRole("group", { name: "Consent clocks" })).not.toBeInTheDocument();
  });
});
