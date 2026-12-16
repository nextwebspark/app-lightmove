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
import type { ReportSettings, ReportTemplate, TemplateRepeat } from "../api/types";
import {
  aReportTemplate,
  aTemplateLeftover,
  aTemplatePart,
  aTemplateRepeat,
} from "../test/templateFixtures";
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
  changeReportTemplate: vi.fn(),
  changeTemplatePart: vi.fn(),
  confirmTemplatePart: vi.fn(),
  publishReportTemplate: vi.fn(),
  readTemplateAgain: vi.fn(),
  changeTemplateRating: vi.fn(),
  changeTemplateRepeat: vi.fn(),
  decideTemplateLeftovers: vi.fn(),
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

  it("keeps the first tick when a second is made before the first is kept", async () => {
    let answerFirst: (template: ReportTemplate) => void = () => {};
    vi.mocked(reportTemplatesApi.changeReportTemplate)
      .mockReturnValueOnce(new Promise((resolve) => (answerFirst = resolve)))
      .mockResolvedValueOnce(aReportTemplate({ version: 6, defaultAttachments: ["cv", "cover_letter", "reference"] }));
    renderPage(aReportTemplate());
    const ticks = await screen.findByRole("group", { name: "Attach by default" });

    await userEvent.click(within(ticks).getByRole("checkbox", { name: "Cover letter" }));
    await userEvent.click(within(ticks).getByRole("checkbox", { name: "Reference" }));
    answerFirst(aReportTemplate({ version: 5, defaultAttachments: ["cv", "cover_letter"] }));

    await waitFor(() => expect(reportTemplatesApi.changeReportTemplate).toHaveBeenCalledTimes(2));
    expect(vi.mocked(reportTemplatesApi.changeReportTemplate).mock.calls[1][1]).toEqual({
      defaultAttachments: ["cv", "cover_letter", "reference"],
    });
  });

  it("keeps a new instruction when what an empty part does is changed before the instruction is kept", async () => {
    const written = "What they do outside work, from the calls.";
    const withInstruction = aReportTemplate({ version: 5 });
    withInstruction.sections = withInstruction.sections.map((section) => ({
      ...section,
      parts: section.parts.map((part) => (part.id === "part-5" ? { ...part, instruction: written } : part)),
    }));
    let answerFirst: (template: ReportTemplate) => void = () => {};
    vi.mocked(reportTemplatesApi.changeTemplatePart)
      .mockReturnValueOnce(new Promise((resolve) => (answerFirst = resolve)))
      .mockResolvedValueOnce(aReportTemplate({ version: 6 }));
    renderPage(aReportTemplate());

    const instruction = await screen.findByRole("textbox", { name: "Instruction to the AI" });
    await userEvent.clear(instruction);
    await userEvent.type(instruction, written);
    await userEvent.tab();
    await userEvent.selectOptions(screen.getByRole("combobox", { name: "If “Hobbies” is empty" }), "blank");
    answerFirst(withInstruction);

    await waitFor(() => expect(reportTemplatesApi.changeTemplatePart).toHaveBeenCalledTimes(2));
    expect(vi.mocked(reportTemplatesApi.changeTemplatePart).mock.calls[1][2]).toEqual(
      expect.objectContaining({ version: 5, field: "custom", instruction: written, ifEmpty: "blank" }),
    );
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

  it("lists the template's own lines no part fills, and Publish waits until each is kept or removed", async () => {
    vi.mocked(reportTemplatesApi.decideTemplateLeftovers).mockResolvedValue(aReportTemplate({ version: 5 }));
    renderPage(
      aReportTemplate({
        unconfirmed: 4,
        leftovers: [
          aTemplateLeftover(),
          aTemplateLeftover({ paragraph: "d.p16", text: "[phone removed]", reason: "contact" }),
        ],
      }),
    );

    const sentence = await screen.findByTestId("leftover-d.p17");
    expect(
      screen.getByText("Confirm the 2 flagged parts and keep or remove the 2 lines left from the template to publish"),
    ).toBeInTheDocument();
    expect(screen.getByText("2 lines left as the template has them, to keep or remove")).toBeInTheDocument();
    expect(within(screen.getByTestId("leftover-d.p16")).getByText(/held an email or phone/)).toBeInTheDocument();

    await userEvent.click(within(sentence).getByRole("button", { name: "Remove" }));
    await waitFor(() =>
      expect(reportTemplatesApi.decideTemplateLeftovers).toHaveBeenCalledWith("t1", 4, ["d.p17"], "remove"),
    );
  });

  it("removes every undecided line at once", async () => {
    vi.mocked(reportTemplatesApi.decideTemplateLeftovers).mockResolvedValue(aReportTemplate({ version: 5 }));
    renderPage(
      aReportTemplate({
        leftovers: [
          aTemplateLeftover(),
          aTemplateLeftover({ paragraph: "d.p16", text: "[phone removed]", reason: "contact" }),
          aTemplateLeftover({ paragraph: "d.p9", text: "University: xxx", decision: "keep" }),
        ],
      }),
    );

    await userEvent.click(await screen.findByRole("button", { name: "Remove all 2" }));

    await waitFor(() =>
      expect(reportTemplatesApi.decideTemplateLeftovers).toHaveBeenCalledWith("t1", 4, ["d.p17", "d.p16"], "remove"),
    );
  });

  it("takes a repeat's further examples out unless kept, and confirms a block the reading was unsure of", async () => {
    const withRepeat = (version: number, repeat: Partial<TemplateRepeat>) => {
      const template = aReportTemplate({ version });
      template.sections[1].repeats = [aTemplateRepeat({ examples: 2, ...repeat })];
      return template;
    };
    vi.mocked(reportTemplatesApi.changeTemplateRepeat).mockResolvedValue(withRepeat(5, { confirmed: true }));
    renderPage(withRepeat(4, { flagged: true }));

    const repeat = await screen.findByTestId("repeat-repeat-1");
    expect(within(repeat).getByText("2 more example blocks follow the first, taken out of each report.")).toBeInTheDocument();

    await userEvent.click(within(repeat).getByRole("button", { name: "Confirm" }));
    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplateRepeat).toHaveBeenCalledWith("t1", "repeat-1", 4, false),
    );
    expect(await within(repeat).findByText("✓ Confirmed")).toBeInTheDocument();
    await userEvent.click(within(repeat).getByRole("radio", { name: "Keep them in each report" }));
    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplateRepeat).toHaveBeenLastCalledWith("t1", "repeat-1", 5, true),
    );
  });

  it("sends a repeat nothing inside fills back to a new reading, with no Confirm to keep the example", async () => {
    const template = aReportTemplate();
    template.sections[1].repeats = [aTemplateRepeat({ filled: false, flagged: true, examples: 2 })];
    renderPage(template);

    const repeat = await screen.findByTestId("repeat-repeat-1");
    expect(
      within(repeat).getByText(/Nothing inside is filled yet, so each item would print the template's example/),
    ).toBeInTheDocument();
    expect(within(repeat).queryByRole("button", { name: "Confirm" })).not.toBeInTheDocument();
    expect(within(repeat).queryByRole("radio")).not.toBeInTheDocument();
  });

  it("leaves a part the reading could not place out of the report, or keeps its words", async () => {
    vi.mocked(reportTemplatesApi.changeTemplatePart).mockResolvedValue(aReportTemplate({ version: 5 }));
    const template = aReportTemplate();
    template.sections[2].parts[1] = aTemplatePart({
      id: "part-6",
      asks: "a shape on page 4",
      kind: "unsupported",
      field: null,
      fieldLabel: null,
      flagged: true,
    });
    renderPage(template);

    const unplaced = await screen.findByTestId("part-part-6");
    expect(within(unplaced).getByRole("button", { name: "Keep as written" })).toBeInTheDocument();
    await userEvent.click(within(unplaced).getByRole("button", { name: "Leave out" }));

    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplatePart).toHaveBeenCalledWith("t1", "part-6", {
        version: 4,
        kind: "removed",
        field: null,
        label: null,
        instruction: null,
        ifEmpty: "hide",
      }),
    );
  });

  it("names the rating's levels with the bands", async () => {
    vi.mocked(reportTemplatesApi.changeTemplateRating).mockResolvedValue(aReportTemplate({ version: 5 }));
    renderPage(aReportTemplate());

    const first = await screen.findByRole("textbox", { name: "Level 1 name" });
    await userEvent.clear(first);
    await userEvent.type(first, "Basic");
    await userEvent.click(screen.getByRole("button", { name: "Save scale" }));

    await waitFor(() =>
      expect(reportTemplatesApi.changeTemplateRating).toHaveBeenCalledWith(
        "t1",
        4,
        ["Basic", "", "", "", "High"],
        [2, 4, 6, 8],
        true,
      ),
    );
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
