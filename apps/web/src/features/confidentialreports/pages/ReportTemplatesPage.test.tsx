import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { saveBlob } from "../../../lib/saveBlob";
import * as reportSettingsApi from "../api/reportSettingsApi";
import type { ReportSettings } from "../api/types";
import { ReportTemplatesPage } from "./ReportTemplatesPage";

vi.mock("../api/reportSettingsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportSettingsApi")>()),
  getReportSettings: vi.fn(),
  downloadStandardStartingPoint: vi.fn(),
}));
vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

const SETTINGS: ReportSettings = {
  accentColour: "#1F2A37",
  defaultAccentColour: "#1F2A37",
  showCreditLine: true,
  printLogo: null,
  workspaceLogo: false,
  pdfPreview: true,
  defaultAttachments: ["cv"],
  updatedAt: null,
};

function renderPage() {
  return render(
    <MemoryRouter>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <ReportTemplatesPage />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("ReportTemplatesPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue(SETTINGS);
  });

  it("lists Standard first, built in, the default and ready, opening its branding", async () => {
    renderPage();

    const standard = await screen.findByRole("link", { name: /Standard/ });
    expect(standard).toHaveAttribute("href", "/settings/report-templates/standard");
    expect(screen.getByText("Built in")).toBeInTheDocument();
    expect(screen.getByText("Default")).toBeInTheDocument();
    expect(screen.getByText("Ready")).toBeInTheDocument();
    expect(screen.getByText("—")).toBeInTheDocument();
  });

  it("downloads Standard as a starting point from its ⋯", async () => {
    const template = new Blob(["docx"]);
    vi.mocked(reportSettingsApi.downloadStandardStartingPoint).mockResolvedValue(template);
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Actions for Standard" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Download as a starting point" }));

    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(template, "Standard confidential report.docx"));
  });

  it("says why the templates could not be read rather than drawing an empty list", async () => {
    vi.mocked(reportSettingsApi.getReportSettings).mockRejectedValue(
      new ApiRequestError({
        code: "FORBIDDEN",
        detail: "x",
        status: 403,
        correlationId: "c1",
      }),
    );
    renderPage();

    expect(await screen.findByText(/./, { selector: "p" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: /Standard/ })).not.toBeInTheDocument();
  });
});
