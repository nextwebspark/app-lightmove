import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { aUser, aWorkspace } from "../../../test/fixtures/user";
import type { WorkspaceMode } from "../../auth/api/types";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import type { ReportSettings, ReportTemplate } from "../api/types";
import { aReportTemplate, aTemplatePart } from "../test/templateFixtures";
import { ReportTemplateReviewPage } from "./ReportTemplateReviewPage";

const session = vi.hoisted(() => ({ mode: "COMPANY" as WorkspaceMode }));
vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: aUser({ workspace: aWorkspace({ mode: session.mode }) }) }),
}));
vi.mock("../api/reportSettingsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportSettingsApi")>()),
  getReportSettings: vi.fn(),
}));
vi.mock("../api/reportTemplatesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportTemplatesApi")>()),
  getReportTemplate: vi.fn(),
  changeTemplatePart: vi.fn(),
  confirmTemplatePart: vi.fn(),
  publishReportTemplate: vi.fn(),
  readTemplateAgain: vi.fn(),
  changeTemplateRating: vi.fn(),
}));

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

function renderPage(template: ReportTemplate) {
  vi.mocked(reportTemplatesApi.getReportTemplate).mockResolvedValue(template);
  return render(
    <MemoryRouter initialEntries={["/settings/report-templates/t1"]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <Routes>
            <Route path="/settings/report-templates/:templateId" element={<ReportTemplateReviewPage />} />
          </Routes>
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

const settled = () =>
  aReportTemplate({
    unconfirmed: 0,
    sections: [
      {
        title: "CANDIDATE REPORT",
        parts: [aTemplatePart({ id: "part-1", asks: "Name", field: "candidate.name", fieldLabel: "Candidate's name" })],
        repeats: [],
        choices: [],
      },
    ],
  });

describe("ReportTemplateReviewPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue(SETTINGS);
  });

  it("shows what the reading found by section, a flagged part waiting, and why Publish waits", async () => {
    renderPage(aReportTemplate());

    expect(await screen.findByRole("heading", { name: "Board shortlist profile" })).toBeInTheDocument();
    expect(screen.getByText("6 parts filled from the CV, the record and the assessment")).toBeInTheDocument();
    expect(screen.getByText("1 part not understood, kept as the template has it")).toBeInTheDocument();
    expect(screen.getByRole("region", { name: "CAREER" })).toBeInTheDocument();
    expect(within(screen.getByTestId("part-part-3")).getByText("AI unsure · confirm")).toBeInTheDocument();
    expect(within(screen.getByTestId("part-part-2")).getByText(/Never written or guessed by the AI/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Publish" })).toBeDisabled();
    expect(screen.getByText("Confirm the 2 flagged parts to publish")).toBeInTheDocument();
  });

  it("names the client field in the workspace's own words", async () => {
    session.mode = "COMPANY";
    renderPage(aReportTemplate());

    const picker = await screen.findByRole("combobox", { name: "What fills “Name”" });

    expect(within(picker).getByRole("option", { name: "Business unit" })).toBeInTheDocument();
    expect(within(picker).queryByRole("option", { name: "Client" })).not.toBeInTheDocument();
  });

  it("keeps a new field for a part the moment it is picked, in the field's kind", async () => {
    vi.mocked(reportTemplatesApi.changeTemplatePart).mockResolvedValue(aReportTemplate({ version: 5 }));
    renderPage(aReportTemplate());

    await userEvent.selectOptions(await screen.findByRole("combobox", { name: "What fills “Name”" }), "evaluation.brings");

    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplatePart).toHaveBeenCalledWith("t1", "part-1", {
        version: 4,
        kind: "list",
        field: "evaluation.brings",
        label: null,
        instruction: null,
        ifEmpty: "hide",
      }),
    );
  });

  it("keeps the AI's instruction when the box is left, and confirms a flagged part", async () => {
    vi.mocked(reportTemplatesApi.changeTemplatePart).mockResolvedValue(aReportTemplate({ version: 5 }));
    vi.mocked(reportTemplatesApi.confirmTemplatePart).mockResolvedValue(aReportTemplate({ version: 5 }));
    renderPage(aReportTemplate());

    const instruction = await screen.findByRole("textbox", { name: "Instruction to the AI" });
    await userEvent.clear(instruction);
    await userEvent.type(instruction, "What they do outside work, from the calls.");
    await userEvent.tab();
    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplatePart).toHaveBeenCalledWith(
        "t1",
        "part-5",
        expect.objectContaining({ field: "custom", label: "Hobbies", instruction: "What they do outside work, from the calls." }),
      ),
    );
    await userEvent.click(within(screen.getByTestId("part-part-3")).getByRole("button", { name: "Confirm" }));

    await waitFor(() => expect(reportTemplatesApi.confirmTemplatePart).toHaveBeenCalledWith("t1", "part-3", 5));
  });

  it("sends each change against the version the one before it left", async () => {
    vi.mocked(reportTemplatesApi.changeTemplatePart)
      .mockResolvedValueOnce(aReportTemplate({ version: 5 }))
      .mockResolvedValueOnce(aReportTemplate({ version: 6 }));
    renderPage(aReportTemplate());

    await userEvent.selectOptions(await screen.findByRole("combobox", { name: "What fills “Name”" }), "candidate.location");
    await userEvent.selectOptions(screen.getByRole("combobox", { name: "If “Current package” is empty" }), "blank");

    await waitFor(() => expect(reportTemplatesApi.changeTemplatePart).toHaveBeenCalledTimes(2));
    expect(vi.mocked(reportTemplatesApi.changeTemplatePart).mock.calls[1][2].version).toBe(5);
  });

  it("confirms a part the AI writes that was read with no label by giving it its words as one", async () => {
    vi.mocked(reportTemplatesApi.changeTemplatePart).mockResolvedValue(aReportTemplate({ version: 5 }));
    const unlabelled = aReportTemplate();
    unlabelled.sections[2].parts[0] = { ...unlabelled.sections[2].parts[0], label: null };
    renderPage(unlabelled);

    await userEvent.click(within(await screen.findByTestId("part-part-5")).getByRole("button", { name: "Confirm" }));

    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplatePart).toHaveBeenCalledWith(
        "t1",
        "part-5",
        expect.objectContaining({ field: "custom", label: "Hobbies", instruction: "The candidate's hobbies, in a few words." }),
      ),
    );
    expect(reportTemplatesApi.confirmTemplatePart).not.toHaveBeenCalled();
  });

  it("publishes once nothing waits on the admin", async () => {
    vi.mocked(reportTemplatesApi.publishReportTemplate).mockResolvedValue({ ...settled(), status: "ready" });
    renderPage(settled());

    await userEvent.click(await screen.findByRole("button", { name: "Publish" }));

    await waitFor(() => expect(reportTemplatesApi.publishReportTemplate).toHaveBeenCalledWith("t1", 4));
    expect(
      await screen.findByText("Board shortlist profile is ready: researchers can pick it on the Assessment tab"),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Make default" })).toBeInTheDocument();
  });

  it("holds score bands out of order before anything is sent", async () => {
    renderPage(aReportTemplate());

    const second = await screen.findByRole("textbox", { name: "Level 2 ends at" });
    await userEvent.clear(second);
    await userEvent.type(second, "1");

    expect(screen.getByText("Each band must end above the one before it, and below 10.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save scale" })).toBeDisabled();
    expect(reportTemplatesApi.changeTemplateRating).not.toHaveBeenCalled();
  });

  it("reads the template again with the admin's hint", async () => {
    vi.mocked(reportTemplatesApi.readTemplateAgain).mockResolvedValue(aReportTemplate({ readStatus: "queued" }));
    renderPage(aReportTemplate());

    const read = await screen.findByRole("button", { name: "Read again with this hint" });
    expect(read).toBeDisabled();
    await userEvent.type(screen.getByRole("textbox", { name: "A hint for reading the template again" }), "The table is the career");
    await userEvent.click(read);

    await waitFor(() =>
      expect(reportTemplatesApi.readTemplateAgain).toHaveBeenCalledWith("t1", 4, "The table is the career"),
    );
    expect(await screen.findByText(/Reading the template… Usually under a minute/)).toBeInTheDocument();
  });

  it("says why a reading failed, and reads it again without a hint", async () => {
    vi.mocked(reportTemplatesApi.readTemplateAgain).mockResolvedValue(aReportTemplate({ readStatus: "queued" }));
    renderPage(aReportTemplate({ readStatus: "failed", readFailure: "aiUnavailable" }));

    expect(await screen.findByText("The AI couldn't be reached. Read it again in a few minutes.")).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "CAREER" })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Read it again" }));

    await waitFor(() => expect(reportTemplatesApi.readTemplateAgain).toHaveBeenCalledWith("t1", 4, ""));
  });
});
