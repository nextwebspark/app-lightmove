import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { messageFor } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import type { ReportSettings } from "../api/types";
import { aReportTemplate, aTemplateSummary } from "../test/templateFixtures";
import { ReportTemplatesPage } from "./ReportTemplatesPage";

vi.mock("../api/reportSettingsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportSettingsApi")>()),
  getReportSettings: vi.fn(),
  downloadStandardStartingPoint: vi.fn(),
}));
vi.mock("../api/reportTemplatesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportTemplatesApi")>()),
  listReportTemplates: vi.fn(),
  getReportTemplate: vi.fn(),
  uploadReportTemplate: vi.fn(),
  changeReportTemplate: vi.fn(),
  makeDefaultTemplate: vi.fn(),
  deleteReportTemplate: vi.fn(),
  downloadTaggedTemplate: vi.fn(),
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

function failure(code: string, status: number) {
  return new ApiRequestError({ code, detail: "x", status, correlationId: "none" });
}

function renderPage() {
  return render(
    <MemoryRouter initialEntries={["/settings/report-templates"]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <Routes>
            <Route path="/settings/report-templates" element={<ReportTemplatesPage />} />
            <Route path="/settings/report-templates/:templateId" element={<p>Field review</p>} />
          </Routes>
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("ReportTemplatesPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue(SETTINGS);
    vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([]);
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

  it("lists the firm's own templates after Standard, a draft saying what waits on you", async () => {
    vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([
      aTemplateSummary({ id: "t1", name: "Candidate report", status: "ready", isDefault: true, filled: 31 }),
      aTemplateSummary({ id: "t2", name: "Board shortlist profile", status: "draft", unconfirmed: 3 }),
    ]);
    renderPage();

    const board = await screen.findByRole("link", { name: /Board shortlist profile/ });
    expect(board).toHaveAttribute("href", "/settings/report-templates/t2");
    expect(within(board).getByText("Board_profile.docx · 3 parts need you")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Actions for Board shortlist profile — it needs you" }),
    ).toBeInTheDocument();
    expect(within(screen.getByRole("link", { name: /Standard/ })).queryByText("Default")).not.toBeInTheDocument();
    expect(within(screen.getByRole("link", { name: /Candidate report/ })).getByText("Default")).toBeInTheDocument();
  });

  it("makes Standard the default again from its ⋯", async () => {
    vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([
      aTemplateSummary({ id: "t1", name: "Candidate report", status: "ready", isDefault: true }),
    ]);
    vi.mocked(reportTemplatesApi.makeDefaultTemplate).mockResolvedValue(undefined);
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Actions for Standard" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Make default" }));

    await waitFor(() => expect(reportTemplatesApi.makeDefaultTemplate).toHaveBeenCalledWith(null));
    expect(await screen.findByText("Standard is now the default for new reports")).toBeInTheDocument();
  });

  it("deletes a template once confirmed, saying the default goes back to Standard", async () => {
    vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([
      aTemplateSummary({ id: "t1", name: "Candidate report", status: "ready", isDefault: true }),
    ]);
    vi.mocked(reportTemplatesApi.deleteReportTemplate).mockResolvedValue(undefined);
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: "Actions for Candidate report" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Delete" }));
    expect(screen.getByText("It's the default. New reports go back to Standard.")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Delete template" }));

    await waitFor(() => expect(reportTemplatesApi.deleteReportTemplate).toHaveBeenCalledWith("t1"));
    expect(
      await screen.findByText("Candidate report deleted. Reports already created from it stay in Documents."),
    ).toBeInTheDocument();
  });

  it("uploads a template, follows its reading, and opens its fields under the name given", async () => {
    vi.mocked(reportTemplatesApi.uploadReportTemplate).mockResolvedValue(
      aReportTemplate({ id: "t9", name: "Board_profile", readStatus: "queued", filled: 0, unconfirmed: 0, sections: [] }),
    );
    vi.mocked(reportTemplatesApi.getReportTemplate).mockResolvedValue(
      aReportTemplate({ id: "t9", name: "Board_profile", filled: 6, unconfirmed: 2 }),
    );
    vi.mocked(reportTemplatesApi.changeReportTemplate).mockResolvedValue(
      aReportTemplate({ id: "t9", name: "Board shortlist profile" }),
    );
    renderPage();

    await userEvent.click(await screen.findByRole("button", { name: /Upload template/ }));
    await userEvent.upload(
      screen.getByLabelText("Choose a Word file"),
      new File(["docx"], "Board_profile.docx", { type: "application/octet-stream" }),
    );

    expect(await screen.findByText("We'll fill 6 parts")).toBeInTheDocument();
    expect(screen.getByText("1 part not understood, kept as the template has it")).toBeInTheDocument();
    const name = screen.getByRole("textbox", { name: /^Name/ });
    await userEvent.clear(name);
    await userEvent.type(name, "Board shortlist profile");
    await userEvent.click(screen.getByRole("button", { name: "Review fields" }));

    await waitFor(() =>
      expect(reportTemplatesApi.changeReportTemplate).toHaveBeenCalledWith("t9", { name: "Board shortlist profile" }),
    );
    expect(await screen.findByText("Field review")).toBeInTheDocument();
  });

  it("says why a template is refused and offers another file", async () => {
    vi.mocked(reportTemplatesApi.uploadReportTemplate).mockRejectedValue(failure("REPORT_TEMPLATE_NOT_WORD", 400));
    const user = userEvent.setup({ applyAccept: false });
    renderPage();

    await user.click(await screen.findByRole("button", { name: /Upload template/ }));
    await user.upload(screen.getByLabelText("Choose a Word file"), new File(["%PDF"], "Board_profile.pdf"));

    expect(await screen.findByText("Upload the Word version of this template")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Choose another file" }));
    expect(screen.getByLabelText("Choose a Word file")).toBeInTheDocument();
  });

  it("says the firm's templates could not be read rather than listing Standard alone", async () => {
    vi.mocked(reportTemplatesApi.listReportTemplates).mockRejectedValue(failure("FORBIDDEN", 403));
    renderPage();

    expect(await screen.findByText(messageFor(failure("FORBIDDEN", 403)))).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: /Standard/ })).not.toBeInTheDocument();
  });

  it("says why the templates could not be read rather than drawing an empty list", async () => {
    vi.mocked(reportSettingsApi.getReportSettings).mockRejectedValue(failure("FORBIDDEN", 403));
    renderPage();

    expect(await screen.findByText(/./, { selector: "p" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: /Standard/ })).not.toBeInTheDocument();
  });
});
