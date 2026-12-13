import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiRequestError } from "../../../lib/apiClient";
import * as privacyPageApi from "../api/privacyPageApi";
import { UNCAVA_NOTICE_LABEL } from "../lib/privacyPageCopy";
import { STANDARD_NOTICE } from "../lib/hostedNoticeFixtures";
import HostedPrivacyNoticePage from "./HostedPrivacyNoticePage";

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: null, loading: false }),
}));

vi.mock("../api/privacyPageApi", async (importOriginal) => ({
  ...(await importOriginal<typeof privacyPageApi>()),
  getHostedNotice: vi.fn(),
}));

function renderPage() {
  return render(
    <MemoryRouter initialEntries={["/privacy-notice/0123456789abcdef0123456789abcdef"]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <Routes>
          <Route path="/privacy-notice/:key" element={<HostedPrivacyNoticePage />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("HostedPrivacyNoticePage", () => {
  beforeEach(() => vi.clearAllMocks());

  it("draws the firm's notice section by section, with its address to write to and the edition read", async () => {
    vi.mocked(privacyPageApi.getHostedNotice).mockResolvedValue(STANDARD_NOTICE);
    renderPage();

    expect(await screen.findByRole("heading", { name: "Privacy notice for candidates" })).toBeInTheDocument();
    expect(privacyPageApi.getHostedNotice).toHaveBeenCalledWith(
      "0123456789abcdef0123456789abcdef",
      expect.anything(),
    );
    expect(screen.getAllByRole("heading", { level: 2 }).map((heading) => heading.textContent)).toEqual([
      "Who is responsible for your data",
      "What we hold about you",
      "Where it comes from",
      "Why we use it",
      "Our legal basis",
      "Who sees it",
      "Transfers to other countries",
      "How we use AI",
      "How long we keep it",
      "Your rights",
      "Changes to this notice",
    ]);
    const who = screen.getByRole("region", { name: "Who is responsible for your data" });
    expect(within(who).getByRole("link", { name: "privacy@meridian.example" })).toHaveAttribute(
      "href",
      "mailto:privacy@meridian.example",
    );
    expect(screen.getByText(/Version uncava-2026-12-13 · Last updated 13 Dec 2026/)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: UNCAVA_NOTICE_LABEL })).toHaveAttribute(
      "href",
      "https://uncava.com/executive-privacy",
    );
  });

  it("points to the firm's own notice once it links one", async () => {
    vi.mocked(privacyPageApi.getHostedNotice).mockResolvedValue({
      firmName: STANDARD_NOTICE.firmName,
      replacedBy: "https://meridian.example/privacy",
      uncavaNoticeUrl: STANDARD_NOTICE.uncavaNoticeUrl,
    });
    renderPage();

    expect(await screen.findByRole("heading", { name: "This notice has moved" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Read Meridian Search Partners FZ-LLC's privacy notice/ })).toHaveAttribute(
      "href",
      "https://meridian.example/privacy",
    );
    expect(screen.queryByRole("heading", { name: "Privacy notice for candidates" })).not.toBeInTheDocument();
  });

  it("says the notice isn't available for a key that names no firm", async () => {
    vi.mocked(privacyPageApi.getHostedNotice).mockRejectedValue(
      new ApiRequestError({ code: "NOT_FOUND", detail: "Not found", status: 404, correlationId: "c1" }),
    );
    renderPage();

    expect(await screen.findByRole("alert")).toHaveTextContent("This notice isn't available");
  });
});
