import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { saveBlob } from "../../../lib/saveBlob";
import { aUser, aWorkspace } from "../../../test/fixtures/user";
import type { WorkspaceMode } from "../../auth/api/types";
import * as documentsApi from "../../candidates/api/documentsApi";
import type { PersonDocument } from "../../candidates/api/types";
import * as reportApi from "../api/confidentialReportApi";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import { CONFIDENTIAL_REPORT_KEY } from "../api/confidentialReportApi";
import type { ConfidentialReport, ReportSettings } from "../api/types";
import { aDraftedReport, anUploadedReport } from "../test/reportFixtures";
import { aTemplateSummary } from "../test/templateFixtures";
import { ConfidentialReportCard } from "./ConfidentialReportCard";

vi.mock("../api/confidentialReportApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/confidentialReportApi")>()),
  getConfidentialReport: vi.fn(),
  startConfidentialReport: vi.fn(),
  keepConfidentialReportDraft: vi.fn(),
  createConfidentialReport: vi.fn(),
  discardConfidentialReport: vi.fn(),
  downloadConfidentialReportPdf: vi.fn(),
  previewConfidentialReport: vi.fn(),
}));
vi.mock("../api/reportSettingsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportSettingsApi")>()),
  getReportSettings: vi.fn(),
}));
vi.mock("../api/reportTemplatesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/reportTemplatesApi")>()),
  listReportTemplates: vi.fn(),
}));
vi.mock("../../candidates/api/documentsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/documentsApi")>()),
  listDocuments: vi.fn(),
  uploadDocument: vi.fn(),
  documentContent: vi.fn(),
  documentPdf: vi.fn(),
}));
vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));
const session = vi.hoisted(() => ({ mode: "COMPANY" as WorkspaceMode }));
vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({
    user: aUser({ fullName: "Yara Haddad", title: "Partner", workspace: aWorkspace({ mode: session.mode }) }),
  }),
}));

const NONE: ConfidentialReport = {
  status: "none",
  failure: null,
  template: null,
  templateId: null,
  templateName: null,
  cvVersionId: null,
  version: null,
  draft: null,
  documentId: null,
  attachments: [],
  updatedAt: null,
  expiresAt: null,
};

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

const CV: PersonDocument = {
  id: "cv-doc",
  category: "cv",
  title: "Margot CV",
  primaryCv: true,
  projectId: null,
  projectTitle: null,
  createdBy: "u1",
  createdByName: "Yara Haddad",
  createdAt: "2026-11-01T09:00:00Z",
  updatedAt: "2026-11-01T09:00:00Z",
  removable: true,
  versions: [
    {
      id: "cv-v2",
      versionNo: 2,
      fileName: "Margot_CV.pdf",
      contentType: "application/pdf",
      sizeBytes: 1000,
      uploadedBy: "u1",
      uploadedByName: "Yara Haddad",
      uploadedAt: "2026-11-02T09:00:00Z",
      previewable: true,
      pdfConvertible: false,
      removable: true,
    },
  ],
};

const REFERENCE: PersonDocument = {
  ...CV,
  id: "ref-doc",
  category: "reference",
  title: "Reference Harbourline",
  primaryCv: false,
  versions: [{ ...CV.versions[0], id: "ref-v1", versionNo: 1, fileName: "Reference_Harbourline.pdf" }],
};

const FILED: PersonDocument = {
  ...CV,
  id: "report-doc",
  category: "confidential_report",
  primaryCv: false,
  versions: [
    {
      ...CV.versions[0],
      id: "report-v2",
      versionNo: 2,
      fileName: "Margot_Ellery_Confidential_report.docx",
      contentType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      pdfConvertible: true,
    },
  ],
};

function failure(code: string, status: number) {
  return new ApiRequestError({ code, detail: "x", status, correlationId: "none" });
}

function renderCard(client = new QueryClient({ defaultOptions: { queries: { retry: false } } })) {
  return render(
    <MemoryRouter>
      <QueryClientProvider client={client}>
        <ToastProvider>
          <ConfidentialReportCard
            projectId="p1"
            candidateId="c1"
            candidateName="Margot Ellery"
            positionTitle="Chief Financial Officer"
            compensation={null}
            scorecard={undefined}
          />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("ConfidentialReportCard", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    session.mode = "COMPANY";
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV]);
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue(SETTINGS);
    vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([]);
  });

  it("previews the draft with the changes on screen as a PDF, saving nothing", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    const pdf = new Blob(["%PDF"]);
    vi.mocked(reportApi.previewConfidentialReport).mockResolvedValue(pdf);
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    const mobility = screen.getByRole("textbox", { name: "Mobility" });
    await userEvent.clear(mobility);
    await userEvent.type(mobility, "Open to Riyadh");
    await userEvent.click(await screen.findByRole("button", { name: /Preview PDF/ }));

    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(pdf, "Margot_Ellery_Confidential_report_preview.pdf"));
    expect(reportApi.previewConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
      version: 3,
      fields: [{ key: "mobility", value: "Open to Riyadh" }],
    });
    expect(reportApi.keepConfidentialReportDraft).not.toHaveBeenCalled();
  });

  it("a preview refused as stale waits on Reload, as a Keep would, and a nameless draft offers none", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    vi.mocked(reportApi.previewConfidentialReport).mockRejectedValue(failure("CONFIDENTIAL_REPORT_STALE", 409));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await userEvent.click(await screen.findByRole("button", { name: /Preview PDF/ }));

    expect(
      await screen.findByText("This draft changed since you opened it. Reload it to see the latest."),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Reload" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Preview PDF/ })).toBeDisabled();
    await userEvent.click(screen.getByRole("button", { name: "Reload" }));
    await userEvent.clear(screen.getByRole("textbox", { name: "Name" }));

    expect(screen.getByRole("button", { name: /Preview PDF/ })).toBeDisabled();
  });

  it("says the draft is gone when a Keep finds it expired", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    vi.mocked(reportApi.keepConfidentialReportDraft).mockRejectedValue(failure("CONFIDENTIAL_REPORT_NOT_READY", 409));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({ status: "created", documentId: "report-doc", draft: null }),
    );
    await userEvent.type(screen.getByRole("textbox", { name: "Location" }), " (Marina)");
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    await waitFor(() => expect(screen.queryByRole("textbox", { name: "Location" })).not.toBeInTheDocument());
    expect(screen.getByText("This report's draft isn't here: it expired, or a new one is being made.")).toBeInTheDocument();
  });

  it("offers no preview where no converter makes PDFs", async () => {
    vi.mocked(reportSettingsApi.getReportSettings).mockResolvedValue({ ...SETTINGS, pdfPreview: false });
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await waitFor(() => expect(reportSettingsApi.getReportSettings).toHaveBeenCalled());
    await act(async () => {
      await vi.mocked(reportSettingsApi.getReportSettings).mock.results[0].value;
    });

    expect(screen.queryByRole("button", { name: /Preview PDF/ })).not.toBeInTheDocument();
  });

  it("says when a draft expires, in its last week only", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({ expiresAt: new Date(Date.now() + 3 * 24 * 60 * 60 * 1000).toISOString() }),
    );
    renderCard();

    expect(await screen.findByText(/^Draft ready · 1 value to settle · 2 empty · expires /)).toBeInTheDocument();
  });

  it("leaves the expiry out while the draft has weeks to go", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({ expiresAt: new Date(Date.now() + 20 * 24 * 60 * 60 * 1000).toISOString() }),
    );
    renderCard();

    expect(await screen.findByText("Draft ready · 1 value to settle · 2 empty")).toBeInTheDocument();
    expect(screen.queryByText(/expires/)).not.toBeInTheDocument();
  });

  it("offers no Edit and re-create once the created report's draft has expired", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({ status: "created", documentId: "report-doc", draft: null }),
    );
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "More for this report" }));

    expect(screen.getByRole("menuitem", { name: /Edit and re-create/ })).toBeDisabled();
    expect(screen.getByText("Its draft has expired; start a new draft to change it")).toBeInTheDocument();
    expect(screen.getByText("Read the sources again for a new draft to edit")).toBeInTheDocument();
  });

  it("names the report's reader in the workspace's own words", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
    const { unmount } = renderCard();
    expect(await screen.findByText(/^The report the hiring manager reads on this candidate/)).toBeInTheDocument();
    unmount();

    session.mode = "AGENCY";
    renderCard();
    expect(await screen.findByText(/^The report the client contact reads on this candidate/)).toBeInTheDocument();
  });

  it("keeps the card when a background read fails after the report has been read", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    renderCard(client);
    expect(await screen.findByRole("button", { name: "Review draft" })).toBeInTheDocument();

    vi.mocked(reportApi.getConfidentialReport).mockRejectedValue(failure("INTERNAL_ERROR", 500));
    await act(() => client.refetchQueries({ queryKey: CONFIDENTIAL_REPORT_KEY("p1", "c1") }));

    await waitFor(() => expect(client.getQueryState(CONFIDENTIAL_REPORT_KEY("p1", "c1"))?.status).toBe("error"));
    expect(screen.getByRole("button", { name: "Review draft" })).toBeInTheDocument();
  });

  it("stops asking for a drafting report once it can no longer be read", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue({ ...NONE, status: "running" });
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    renderCard(client);
    await waitFor(() => expect(reportApi.getConfidentialReport).toHaveBeenCalledTimes(1));

    vi.mocked(reportApi.getConfidentialReport).mockRejectedValue(failure("NOT_FOUND", 404));
    await waitFor(() => expect(client.getQueryState(CONFIDENTIAL_REPORT_KEY("p1", "c1"))?.status).toBe("error"), {
      timeout: 3000,
    });
    const asked = vi.mocked(reportApi.getConfidentialReport).mock.calls.length;
    await new Promise((resolve) => setTimeout(resolve, 2500));

    expect(reportApi.getConfidentialReport).toHaveBeenCalledTimes(asked);
  }, 10_000);

  it("keeps asking for a drafting report after one read fails on its way, and shows the draft once it is ready", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue({ ...NONE, status: "running" });
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    renderCard(client);
    expect(await screen.findByText("Creating the draft")).toBeInTheDocument();

    vi.mocked(reportApi.getConfidentialReport)
      .mockRejectedValueOnce(failure("INTERNAL_ERROR", 503))
      .mockResolvedValue(aDraftedReport());

    expect(await screen.findByRole("button", { name: "Review draft" }, { timeout: 6000 })).toBeInTheDocument();
  }, 10_000);

  it("starts again over the report as it was last read, so a draft is only replaced by someone who saw it", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue({
      ...NONE,
      status: "failed",
      failure: "aiUnavailable",
      version: 4,
    });
    vi.mocked(reportApi.startConfidentialReport).mockResolvedValue({ ...NONE, status: "queued", version: 5 });
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Try again" }));
    await screen.findByRole("combobox", { name: "CV" });
    await userEvent.click(screen.getByRole("button", { name: "Start draft" }));

    await waitFor(() =>
      expect(reportApi.startConfidentialReport).toHaveBeenCalledWith("p1", "c1", expect.objectContaining({ version: 4 })),
    );
  });

  it("holds Start while a CV uploads, and files the CV as a new document", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([]);
    vi.mocked(documentsApi.uploadDocument).mockReturnValue(new Promise(() => {}));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
    fireEvent.change(await screen.findByLabelText("CV file"), {
      target: { files: [new File(["cv"], "Margot_CV.pdf", { type: "application/pdf" })] },
    });

    expect(await screen.findByRole("button", { name: "Uploading…" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Start draft" })).toBeDisabled();
    expect(documentsApi.uploadDocument).toHaveBeenCalledWith(expect.anything(), expect.any(File), {
      category: "cv",
      asNewDocument: true,
    });
  });

  it("holds Start and says so when the person's documents could not be read, rather than drafting without a CV", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
    vi.mocked(documentsApi.listDocuments).mockRejectedValue(failure("INTERNAL_ERROR", 500));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));

    expect(await screen.findByText("Something went wrong. Try again.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Start draft" })).toBeDisabled();
    expect(screen.queryByText(/No CV on file/)).not.toBeInTheDocument();
  });

  it("forgets a failed upload once the dialog is closed", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([]);
    vi.mocked(documentsApi.uploadDocument).mockRejectedValue(failure("INTERNAL_ERROR", 500));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
    fireEvent.change(await screen.findByLabelText("CV file"), {
      target: { files: [new File(["cv"], "Margot_CV.pdf", { type: "application/pdf" })] },
    });
    expect(await screen.findByText("Something went wrong. Try again.")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
    await userEvent.click(screen.getByRole("button", { name: "Create confidential report" }));

    expect(await screen.findByText(/No CV on file/)).toBeInTheDocument();
    expect(screen.queryByText("Something went wrong. Try again.")).not.toBeInTheDocument();
  });

  it("starts a draft from the primary CV, and says it is being made", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
    vi.mocked(reportApi.startConfidentialReport).mockResolvedValue({ ...NONE, status: "queued" });
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
    expect(await screen.findByRole("combobox", { name: "CV" })).toHaveValue("cv-v2");
    await userEvent.click(screen.getByRole("button", { name: "Start draft" }));

    await waitFor(() =>
      expect(reportApi.startConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
        template: "standard",
        cvVersionId: "cv-v2",
        version: null,
      }),
    );
    expect(await screen.findByText("Creating the draft")).toBeInTheDocument();
  });

  it("starts from the record alone when the researcher picks no CV", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
    vi.mocked(reportApi.startConfidentialReport).mockResolvedValue({ ...NONE, status: "queued" });
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
    await userEvent.selectOptions(await screen.findByRole("combobox", { name: "CV" }), "No CV — from the record alone");
    await userEvent.click(screen.getByRole("button", { name: "Start draft" }));

    await waitFor(() =>
      expect(reportApi.startConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
        template: "standard",
        cvVersionId: null,
        version: null,
      }),
    );
  });

  it("holds Create until the disagreement is picked, then creates with the pick", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.createConfidentialReport).mockResolvedValue({
      ...drafted,
      status: "created",
      documentId: "report-doc",
    });
    renderCard();

    expect(await screen.findByText("Draft ready · 1 value to settle · 2 empty")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Review draft" }));
    expect(screen.getByRole("button", { name: "Create report" })).toBeDisabled();
    expect(screen.getByText("Settle 1 value where the sources disagree to create the report.")).toBeInTheDocument();

    await userEvent.click(screen.getByRole("radio", { name: /2 months, negotiable/ }));
    await userEvent.click(screen.getByRole("button", { name: "Create report" }));

    await waitFor(() =>
      expect(reportApi.createConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [{ key: "noticePeriod", picked: 1 }],
      }),
    );
    expect(await screen.findByText("Confidential report created. It is in Documents.")).toBeInTheDocument();
  });

  it("keeps only what was changed, and a change becomes the researcher's", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.keepConfidentialReportDraft).mockResolvedValue(drafted);
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    const mobility = screen.getByRole("textbox", { name: "Mobility" });
    await userEvent.clear(mobility);
    await userEvent.type(mobility, "Open to Riyadh");
    expect(screen.getAllByText("You").length).toBeGreaterThan(1);
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    await waitFor(() =>
      expect(reportApi.keepConfidentialReportDraft).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [{ key: "mobility", value: "Open to Riyadh" }],
      }),
    );
  });

  it("says when the draft changed meanwhile, rather than overwriting it, and Reload brings the latest back", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.keepConfidentialReportDraft).mockRejectedValue(failure("CONFIDENTIAL_REPORT_STALE", 409));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue({ ...drafted, version: 4 });
    await userEvent.type(screen.getByRole("textbox", { name: "Location" }), " (Marina)");
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    expect(
      await screen.findByText("This draft changed since you opened it. Reload it to see the latest."),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Keep as draft" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Create report" })).toBeDisabled();
    await userEvent.click(screen.getByRole("button", { name: "Reload" }));

    expect(screen.getByRole("textbox", { name: "Location" })).toHaveValue("Dubai, United Arab Emirates");
    expect(screen.queryByText(/This draft changed since you opened it/)).not.toBeInTheDocument();
    vi.mocked(reportApi.keepConfidentialReportDraft).mockResolvedValue({ ...drafted, version: 5 });
    await userEvent.type(screen.getByRole("textbox", { name: "Location" }), " (Marina)");
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    await waitFor(() =>
      expect(reportApi.keepConfidentialReportDraft).toHaveBeenLastCalledWith("p1", "c1", {
        version: 4,
        fields: [{ key: "location", value: "Dubai, United Arab Emirates (Marina)" }],
      }),
    );
  });

  it("closes without saving once a Keep has failed, instead of sending it again", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    vi.mocked(reportApi.keepConfidentialReportDraft).mockRejectedValue(failure("CONFIDENTIAL_REPORT_STALE", 409));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Location" }), " (Marina)");
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));
    await screen.findByText(/This draft changed since you opened it/);
    await userEvent.click(screen.getByRole("button", { name: "Close" }));

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(reportApi.keepConfidentialReportDraft).toHaveBeenCalledTimes(1);
  });

  it("keeps the review open and sends no Keep when it is closed while Create is on its way", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    vi.mocked(reportApi.createConfidentialReport).mockReturnValue(new Promise(() => {}));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await userEvent.click(screen.getByRole("radio", { name: /2 months, negotiable/ }));
    await userEvent.click(screen.getByRole("button", { name: "Create report" }));
    expect(await screen.findByText("Creating…")).toBeInTheDocument();
    await userEvent.keyboard("{Escape}");
    await userEvent.click(screen.getByRole("button", { name: "Close" }));

    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(reportApi.keepConfidentialReportDraft).not.toHaveBeenCalled();
  });

  it("keeps a picked value's input while it is cleared to be rewritten, and holds Create until it says something", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.createConfidentialReport).mockResolvedValue({ ...drafted, status: "created" });
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await userEvent.click(screen.getByRole("radio", { name: /2 months, negotiable/ }));
    const notice = screen.getByRole("textbox", { name: "Notice period" });
    expect(notice).toHaveFocus();
    await userEvent.clear(notice);

    expect(notice).toBeInTheDocument();
    expect(notice).toHaveFocus();
    expect(screen.queryByRole("radiogroup", { name: /Notice period/ })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Create report" })).toBeDisabled();
    expect(screen.getByText("Settle 1 value where the sources disagree to create the report.")).toBeInTheDocument();
    await userEvent.type(notice, "Ten weeks");
    await userEvent.click(screen.getByRole("button", { name: "Create report" }));

    await waitFor(() =>
      expect(reportApi.createConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [{ key: "noticePeriod", value: "Ten weeks" }],
      }),
    );
  });

  it("lets the researcher write a disputed value without picking one, and go back to the sources' values", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.createConfidentialReport).mockResolvedValue({ ...drafted, status: "created" });
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await userEvent.click(screen.getByRole("button", { name: "Write it yourself" }));
    expect(screen.getByRole("textbox", { name: "Notice period" })).toHaveFocus();
    expect(screen.getByRole("button", { name: "Create report" })).toBeDisabled();
    await userEvent.click(screen.getByRole("button", { name: "Pick from the sources instead" }));
    expect(screen.getByRole("radiogroup", { name: "Notice period: the sources disagree" })).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "Write it yourself" }));
    await userEvent.keyboard("Ten weeks");
    await userEvent.click(screen.getByRole("button", { name: "Create report" }));

    await waitFor(() =>
      expect(reportApi.createConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [{ key: "noticePeriod", value: "Ten weeks" }],
      }),
    );
  });

  it("offers the created report as Word and as PDF, named as filed", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({ status: "created", documentId: "report-doc" }),
    );
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV, FILED]);
    const word = new Blob(["docx"]);
    vi.mocked(documentsApi.documentContent).mockResolvedValue(word);
    renderCard();

    expect(await screen.findByText(/Standard · v2 · Yara Haddad/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /DOCX/ }));

    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(word, "Margot_Ellery_Confidential_report.docx"));
    const pdf = new Blob(["pdf"]);
    vi.mocked(reportApi.downloadConfidentialReportPdf).mockResolvedValue(pdf);
    await userEvent.click(screen.getByRole("button", { name: /PDF/ }));

    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(pdf, "Margot_Ellery_Confidential_report.pdf"));
    expect(reportApi.downloadConfidentialReportPdf).toHaveBeenCalledWith("p1", "c1");
    expect(screen.getByRole("button", { name: /PDF/ })).toHaveAttribute("title", "PDF of the report");
  });

  it("names what the PDF carries, and which attachment was deleted since and is left out", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({
        status: "created",
        documentId: "report-doc",
        attachments: [
          { documentId: "cv-doc", versionId: "cv-v2", fileName: "Margot_CV.pdf", onFile: true },
          { documentId: "ref-doc", versionId: "ref-v1", fileName: "Reference_Harbourline.docx", onFile: false },
        ],
      }),
    );
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV, FILED]);
    renderCard();

    expect(await screen.findByRole("button", { name: /PDF/ })).toHaveAttribute(
      "title",
      "PDF, with Margot_CV.pdf at the end",
    );
    await userEvent.click(
      screen.getByRole("button", { name: "More for this report — an attached document was deleted" }),
    );
    expect(screen.getByText("Reference_Harbourline.docx was deleted. The PDF now leaves it out.")).toBeInTheDocument();
  });

  it("attaches the ticked documents in the order set, and marks the one Create could not add", async () => {
    const drafted = aDraftedReport({
      draft: { ...aDraftedReport().draft!, unsettled: 0, attachments: ["cv-doc"] },
    });
    drafted.draft!.fields = drafted.draft!.fields.map((field) =>
      field.key === "noticePeriod" ? { ...field, value: "3 months", source: "record", settled: true } : field,
    );
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV, REFERENCE, FILED]);
    vi.mocked(reportApi.createConfidentialReport).mockRejectedValue(
      new ApiRequestError({
        code: "CONFIDENTIAL_REPORT_ATTACHMENT_PROTECTED",
        detail: "x",
        status: 422,
        correlationId: "none",
        documentId: "ref-doc",
      }),
    );
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    const list = await screen.findByRole("list", { name: "Documents to attach" });
    expect(within(list).queryByText("Margot_Ellery_Confidential_report.docx")).not.toBeInTheDocument();
    expect(within(list).getByRole("checkbox", { name: "Attach Margot_CV.pdf" })).toHaveAttribute("aria-checked", "true");
    await userEvent.click(within(list).getByRole("checkbox", { name: "Attach Reference_Harbourline.pdf" }));
    within(list).getByRole("button", { name: "Move Reference_Harbourline.pdf" }).focus();
    await userEvent.keyboard("{ArrowUp}");
    expect(screen.getByText("2 documents added after the report, in this order")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Create report" }));

    await waitFor(() =>
      expect(reportApi.createConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [],
        attachments: ["ref-doc", "cv-doc"],
      }),
    );
    expect(await screen.findByText("Can't be added to the PDF — untick it to create the report")).toBeInTheDocument();
    expect(screen.getByText(/An attached PDF is password-protected/)).toBeInTheDocument();
  });

  it("ticks a document uploaded from the review, and one already on file instead of a copy", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.keepConfidentialReportDraft).mockResolvedValue(drafted);
    vi.mocked(documentsApi.uploadDocument).mockRejectedValue(
      new ApiRequestError({
        code: "PERSON_DOCUMENT_DUPLICATE",
        detail: "x",
        status: 409,
        correlationId: "none",
        duplicateOf: { documentId: "cv-doc", versionNo: 2 },
      }),
    );
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await screen.findByRole("list", { name: "Documents to attach" });
    await userEvent.upload(screen.getByLabelText("Document to attach"), new File(["%PDF"], "Margot_CV copy.pdf"));
    expect(await screen.findByRole("checkbox", { name: "Attach Margot_CV.pdf" })).toHaveAttribute(
      "aria-checked",
      "true",
    );
    expect(documentsApi.uploadDocument).toHaveBeenCalledWith(
      { kind: "position", projectId: "p1", candidateId: "c1" },
      expect.any(File),
      { category: "cv", asNewDocument: false },
    );
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    await waitFor(() =>
      expect(reportApi.keepConfidentialReportDraft).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [],
        attachments: ["cv-doc"],
      }),
    );
  });

  it("keeps an upload ticked when another is ticked before the documents are read again", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.keepConfidentialReportDraft).mockResolvedValue(drafted);
    vi.mocked(documentsApi.uploadDocument).mockResolvedValue({
      outcome: "created",
      document: { ...REFERENCE, id: "fresh-doc" },
    });
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await screen.findByRole("list", { name: "Documents to attach" });
    await userEvent.upload(screen.getByLabelText("Document to attach"), new File(["%PDF"], "Reference.pdf"));
    await waitFor(() => expect(documentsApi.uploadDocument).toHaveBeenCalled());
    await userEvent.click(screen.getByRole("checkbox", { name: "Attach Margot_CV.pdf" }));
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    await waitFor(() =>
      expect(reportApi.keepConfidentialReportDraft).toHaveBeenCalledWith("p1", "c1", {
        version: 3,
        fields: [],
        attachments: ["fresh-doc", "cv-doc"],
      }),
    );
  });

  it("explains a CV it could not read, and the retry starts from the record rather than that CV", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue({
      ...NONE,
      status: "failed",
      failure: "cvUnreadable",
      cvVersionId: "cv-v2",
    });
    renderCard();

    expect(await screen.findByText(/The CV couldn't be read/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Try again" }));

    expect(await screen.findByRole("combobox", { name: "CV" })).toHaveValue("");
  });

  it("offers no discard for a new draft over a report already created, which stays in Documents", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport({ documentId: "report-doc" }));
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "More for this draft" }));

    expect(screen.queryByRole("menuitem", { name: "Discard draft" })).not.toBeInTheDocument();
    expect(screen.getByRole("menuitem", { name: /Open in Documents/ })).toBeInTheDocument();
  });

  it("discards a draft only once confirmed", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(aDraftedReport());
    vi.mocked(reportApi.discardConfidentialReport).mockResolvedValue(undefined);
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "More for this draft" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Discard draft" }));
    expect(reportApi.discardConfidentialReport).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole("button", { name: "Discard draft" }));

    await waitFor(() => expect(reportApi.discardConfidentialReport).toHaveBeenCalledWith("p1", "c1"));
  });

  describe("in a firm's uploaded template", () => {
    const BOARD = aTemplateSummary({ id: "t1", name: "Board shortlist profile", status: "ready", isDefault: true });
    const SHORT = aTemplateSummary({ id: "t2", name: "Short profile", status: "ready", fileName: "Short.docx" });
    const DRAFT = aTemplateSummary({ id: "t3", name: "Panel pack", status: "draft" });

    it("starts in the firm's default template, holds back one not yet published, and can start in Standard", async () => {
      vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([BOARD, DRAFT]);
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
      vi.mocked(reportApi.startConfidentialReport).mockResolvedValue({ ...NONE, status: "queued" });
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
      const board = await screen.findByRole("radio", { name: /Board shortlist profile/ });
      expect(board).toHaveAttribute("aria-checked", "true");
      expect(within(board).getByText("Default")).toBeInTheDocument();
      const pending = screen.getByRole("radio", { name: /Panel pack/ });
      expect(pending).toHaveAttribute("aria-disabled", "true");
      await userEvent.click(pending);
      expect(board).toHaveAttribute("aria-checked", "true");
      await userEvent.click(screen.getByRole("button", { name: "Start draft" }));

      await waitFor(() =>
        expect(reportApi.startConfidentialReport).toHaveBeenCalledWith("p1", "c1", {
          templateId: "t1",
          cvVersionId: "cv-v2",
          version: null,
        }),
      );
    });

    it("says when the picked template was taken back, and offers the list again", async () => {
      vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([BOARD]);
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
      vi.mocked(reportApi.startConfidentialReport).mockRejectedValue(
        failure("CONFIDENTIAL_REPORT_TEMPLATE_UNAVAILABLE", 409),
      );
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
      await screen.findByRole("radio", { name: /Board shortlist profile/ });
      vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([{ ...BOARD, status: "draft" }]);
      await userEvent.click(screen.getByRole("button", { name: "Start draft" }));

      expect(await screen.findByText("That template isn't published yet. Pick another, or Standard.")).toBeInTheDocument();
      await waitFor(() => expect(screen.getByRole("radio", { name: /Standard/ })).toHaveAttribute("aria-checked", "true"));
    });

    it("falls back to the default when the picked template was deleted meanwhile", async () => {
      vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([BOARD]);
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(NONE);
      vi.mocked(reportApi.startConfidentialReport).mockRejectedValue(failure("NOT_FOUND", 404));
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Create confidential report" }));
      await screen.findByRole("radio", { name: /Board shortlist profile/ });
      vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([]);
      await userEvent.click(screen.getByRole("button", { name: "Start draft" }));

      await waitFor(() => expect(screen.queryByRole("radio", { name: /Board shortlist profile/ })).not.toBeInTheDocument());
      expect(screen.getByRole("radio", { name: /Standard/ })).toHaveAttribute("aria-checked", "true");
    });

    it("reviews the parts the template asks for, the whole report's and each employer's and role's, sending only the changed", async () => {
      const drafted = anUploadedReport();
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
      vi.mocked(reportApi.keepConfidentialReportDraft).mockResolvedValue(drafted);
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
      expect(
        screen.getByText("Margot Ellery · Chief Financial Officer · Board shortlist profile template"),
      ).toBeInTheDocument();
      expect(screen.getByRole("region", { name: "Written for this template" })).toBeInTheDocument();
      expect(screen.getByRole("textbox", { name: "About the company" })).toHaveValue("A Gulf holding group");
      expect(screen.getByRole("textbox", { name: "Reason for leaving · Finance Director" })).toHaveValue("Promoted");

      const hobbies = screen.getByRole("textbox", { name: "Hobbies" });
      await userEvent.clear(hobbies);
      await userEvent.type(hobbies, "Sailing, chess");
      const reason = screen.getByRole("textbox", { name: "Reason for leaving · Finance Director" });
      await userEvent.clear(reason);
      await userEvent.type(reason, "Promoted to group");
      await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

      await waitFor(() =>
        expect(reportApi.keepConfidentialReportDraft).toHaveBeenCalledWith("p1", "c1", {
          version: 3,
          fields: [],
          written: [{ tag: "custom.hobbies", role: null, value: "Sailing, chess" }],
          career: [
            {
              title: "Harbourline Holdings",
              text: "Group Finance Director · 2019 – Present\nFinance Director · 2015 – 2019",
              written: [{ tag: "customReasonForLeaving", role: 1, value: "Promoted to group" }],
            },
          ],
        }),
      );
    });

    it("keeps a role's part with its role when a role is written in above it", async () => {
      const drafted = anUploadedReport();
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
      vi.mocked(reportApi.keepConfidentialReportDraft).mockResolvedValue(drafted);
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
      const reason = screen.getByRole("textbox", { name: "Reason for leaving · Finance Director" });
      await userEvent.clear(reason);
      await userEvent.type(reason, "Promoted to group");
      const lines = screen.getByRole("textbox", { name: "Harbourline Holdings" });
      fireEvent.change(lines, { target: { value: `Chief Financial Officer · 2025 – Present\n${drafted.draft!.career[0].text}` } });

      expect(screen.getByRole("textbox", { name: "Reason for leaving · Chief Financial Officer" })).toHaveValue("");
      expect(screen.getByRole("textbox", { name: "Reason for leaving · Group Finance Director" })).toHaveValue("Still there");
      expect(screen.getByRole("textbox", { name: "Reason for leaving · Finance Director" })).toHaveValue("Promoted to group");
      await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

      await waitFor(() =>
        expect(vi.mocked(reportApi.keepConfidentialReportDraft).mock.calls[0][2].career?.[0].written).toEqual([
          { tag: "customReasonForLeaving", role: 2, value: "Promoted to group" },
        ]),
      );
    });

    it("refreshes the draft when the template changed since it was written, and says so", async () => {
      const drafted = anUploadedReport();
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
      vi.mocked(reportApi.createConfidentialReport).mockRejectedValue(
        failure("CONFIDENTIAL_REPORT_TEMPLATE_CHANGED", 409),
      );
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
      await userEvent.click(screen.getByRole("radio", { name: /2 months, negotiable/ }));
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue({ ...drafted, version: 4 });
      await userEvent.click(screen.getByRole("button", { name: "Create report" }));

      expect(await screen.findByText(/The template changed since this draft was written/)).toBeInTheDocument();
      await waitFor(() => expect(reportApi.getConfidentialReport).toHaveBeenCalledTimes(2));
      expect(screen.getByRole("radio", { name: /2 months, negotiable/ })).not.toBeChecked();
    });

    it("holds Create on a draft whose template was deleted, and says to start again", async () => {
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
        anUploadedReport({ templateId: null, templateName: null }),
      );
      renderCard();

      await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));

      expect(screen.getByText(/has been deleted. Start a new draft in another template/)).toBeInTheDocument();
      expect(screen.getByText(/its template was deleted/)).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "Create report" })).toBeDisabled();
    });

    it("names the template on the created report, and creates from another with that one picked", async () => {
      vi.mocked(reportTemplatesApi.listReportTemplates).mockResolvedValue([BOARD, SHORT]);
      vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
        anUploadedReport({ status: "created", documentId: "report-doc" }),
      );
      vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV, FILED]);
      renderCard();

      expect(await screen.findByText(/Board shortlist profile · v2 · Yara Haddad/)).toBeInTheDocument();
      await userEvent.click(screen.getByRole("button", { name: "More for this report" }));
      await userEvent.click(await screen.findByRole("menuitem", { name: /Create from another template/ }));

      expect(await screen.findByRole("radio", { name: /Standard/ })).toHaveAttribute("aria-checked", "true");
      expect(screen.getByRole("radio", { name: /Board shortlist profile/ })).toHaveAttribute("aria-checked", "false");
    });
  });
});
