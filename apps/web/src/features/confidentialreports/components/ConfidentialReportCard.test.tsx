import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { saveBlob } from "../../../lib/saveBlob";
import { aUser } from "../../../test/fixtures/user";
import * as documentsApi from "../../candidates/api/documentsApi";
import type { PersonDocument } from "../../candidates/api/types";
import * as reportApi from "../api/confidentialReportApi";
import type { ConfidentialReport } from "../api/types";
import { aDraftedReport } from "../test/reportFixtures";
import { ConfidentialReportCard } from "./ConfidentialReportCard";

vi.mock("../api/confidentialReportApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/confidentialReportApi")>()),
  getConfidentialReport: vi.fn(),
  startConfidentialReport: vi.fn(),
  keepConfidentialReportDraft: vi.fn(),
  createConfidentialReport: vi.fn(),
  discardConfidentialReport: vi.fn(),
}));
vi.mock("../../candidates/api/documentsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/documentsApi")>()),
  listDocuments: vi.fn(),
  uploadDocument: vi.fn(),
  documentContent: vi.fn(),
  documentPdf: vi.fn(),
}));
vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));
vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: aUser({ fullName: "Yara Haddad", title: "Partner" }) }),
}));

const NONE: ConfidentialReport = {
  status: "none",
  failure: null,
  template: null,
  cvVersionId: null,
  version: null,
  draft: null,
  documentId: null,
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

function renderCard() {
  return render(
    <MemoryRouter>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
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
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV]);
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

  it("says when the draft changed meanwhile, rather than overwriting it", async () => {
    const drafted = aDraftedReport();
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(drafted);
    vi.mocked(reportApi.keepConfidentialReportDraft).mockRejectedValue(
      new ApiRequestError({ code: "CONFIDENTIAL_REPORT_STALE", detail: "x", status: 409, correlationId: "c" }),
    );
    renderCard();

    await userEvent.click(await screen.findByRole("button", { name: "Review draft" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Location" }), " (Marina)");
    await userEvent.click(screen.getByRole("button", { name: "Keep as draft" }));

    expect(
      await screen.findByText("This draft changed since you opened it. Reload it to see the latest."),
    ).toBeInTheDocument();
  });

  it("offers the created report as Word, named as filed", async () => {
    vi.mocked(reportApi.getConfidentialReport).mockResolvedValue(
      aDraftedReport({ status: "created", documentId: "report-doc" }),
    );
    const filed: PersonDocument = {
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
          pdfConvertible: true,
        },
      ],
    };
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([CV, filed]);
    const word = new Blob(["docx"]);
    vi.mocked(documentsApi.documentContent).mockResolvedValue(word);
    renderCard();

    expect(await screen.findByText(/Standard · v2 · Yara Haddad/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /DOCX/ }));

    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(word, "Margot_Ellery_Confidential_report.docx"));
    expect(screen.getByRole("button", { name: /PDF/ })).toBeInTheDocument();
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
});
