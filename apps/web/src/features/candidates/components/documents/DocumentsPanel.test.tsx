import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui/Toast";
import { ApiRequestError } from "../../../../lib/apiClient";
import { saveBlob } from "../../../../lib/saveBlob";
import * as documentsApi from "../../api/documentsApi";
import type { DocumentScope } from "../../api/documentsApi";
import type { PersonDocument } from "../../api/types";
import { usePersonDocuments } from "../../lib/usePersonDocuments";
import { DocumentsPanel } from "./DocumentsPanel";

vi.mock("../../api/documentsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof documentsApi>()),
  listDocuments: vi.fn(),
  uploadDocument: vi.fn(),
  uploadVersion: vi.fn(),
  documentPdf: vi.fn(),
}));

vi.mock("../../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

const scope: DocumentScope = { kind: "person", personId: "p1" };

const cv: PersonDocument = {
  id: "d1",
  category: "cv",
  title: "Fatima Al Mazrouei CV",
  primaryCv: true,
  projectId: null,
  projectTitle: null,
  createdBy: "u1",
  createdByName: "Yara Haddad",
  createdAt: "2026-04-14T10:20:00Z",
  updatedAt: "2026-09-12T09:40:00Z",
  removable: true,
  versions: [
    {
      id: "v3",
      versionNo: 3,
      fileName: "Fatima_Al_Mazrouei_CV.pdf",
      contentType: "application/pdf",
      sizeBytes: 412_000,
      uploadedBy: "u2",
      uploadedByName: "Yousef Iman",
      uploadedAt: "2026-09-12T09:40:00Z",
      previewable: true,
      pdfConvertible: false,
      removable: false,
    },
    {
      id: "v1",
      versionNo: 1,
      fileName: "Fatima_CV_2024.docx",
      contentType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      sizeBytes: 86_000,
      uploadedBy: "u1",
      uploadedByName: "Yara Haddad",
      uploadedAt: "2026-04-14T10:20:00Z",
      previewable: false,
      pdfConvertible: true,
      removable: true,
    },
  ],
};

const reference: PersonDocument = {
  ...cv,
  id: "d2",
  category: "reference",
  title: "Reference from Emirates NBD",
  primaryCv: false,
  versions: [
    {
      id: "r1",
      versionNo: 1,
      fileName: "Reference_Emirates_NBD.docx",
      contentType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      sizeBytes: 54_000,
      uploadedBy: "u1",
      uploadedByName: "Yara Haddad",
      uploadedAt: "2026-08-02T11:00:00Z",
      previewable: false,
      pdfConvertible: true,
      removable: true,
    },
  ],
};

function Harness({ onPreview = () => {}, noConsent }: { onPreview?: () => void; noConsent?: { onRecord: () => void } }) {
  const documents = usePersonDocuments(scope);
  return (
    <DocumentsPanel scope={scope} documents={documents} personName="Fatima" onPreview={onPreview} noConsent={noConsent} />
  );
}

function renderPanel(onPreview?: () => void, noConsent?: { onRecord: () => void }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <Harness onPreview={onPreview} noConsent={noConsent} />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

const pdf = (name: string) => new File(["%PDF-1.7"], name, { type: "application/pdf" });

describe("DocumentsPanel", () => {
  beforeEach(() => {
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([cv]);
  });

  it("says a file named like the CV becomes its next version, and keeps it apart on request", async () => {
    const user = userEvent.setup();
    renderPanel();
    await screen.findByText("Fatima Al Mazrouei CV");

    await user.upload(screen.getByLabelText("Choose files to upload"), pdf("fatima_al_mazrouei_cv.pdf"));
    const tray = screen.getByRole("region", { name: "Ready to upload" });
    expect(within(tray).getByText("New version of Fatima_Al_Mazrouei_CV.pdf (v3 → v4)")).toBeInTheDocument();

    await user.click(within(tray).getByRole("switch", { name: "Keep as a separate document" }));
    expect(within(tray).getByText("New document, kept apart from the file of the same name")).toBeInTheDocument();

    vi.mocked(documentsApi.uploadDocument).mockResolvedValue({ outcome: "created", document: cv });
    await user.click(within(tray).getByRole("button", { name: "Upload 1 file" }));
    expect(documentsApi.uploadDocument).toHaveBeenCalledWith(scope, expect.any(File), {
      category: "cv",
      asNewDocument: true,
    });
    expect(await screen.findByText("1 new document — on the timeline")).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Ready to upload" })).not.toBeInTheDocument();
  });

  it("warns, never blocks, when a CV goes up for someone who has not agreed (#1476)", async () => {
    const user = userEvent.setup();
    const onRecord = vi.fn();
    renderPanel(undefined, { onRecord });
    await screen.findByText("Fatima Al Mazrouei CV");

    await user.upload(screen.getByLabelText("Choose files to upload"), pdf("Board_presentation.pdf"));
    const tray = screen.getByRole("region", { name: "Ready to upload" });
    expect(within(tray).queryByText("No consent yet.")).not.toBeInTheDocument();

    await user.upload(screen.getByLabelText("Choose files to upload"), pdf("Fatima_CV_2026.pdf"));
    expect(within(tray).getByText("No consent yet.")).toBeInTheDocument();
    await user.click(within(tray).getByRole("button", { name: "Record their answer" }));
    expect(onRecord).toHaveBeenCalled();
    expect(within(tray).getByRole("button", { name: /Upload 2 files/ })).toBeEnabled();
  });

  it("keeps a file the server already holds in the tray, greyed, naming where it is", async () => {
    const user = userEvent.setup();
    vi.mocked(documentsApi.uploadDocument).mockRejectedValue(
      new ApiRequestError({
        code: "PERSON_DOCUMENT_DUPLICATE",
        detail: "That file is already on this candidate",
        status: 409,
        correlationId: "c",
        duplicateOf: { documentId: "d1", versionNo: 3 },
      }),
    );
    renderPanel();
    await screen.findByText("Fatima Al Mazrouei CV");

    await user.upload(screen.getByLabelText("Choose files to upload"), pdf("Board_pack.pdf"));
    await user.click(screen.getByRole("button", { name: "Upload 1 file" }));

    expect(await screen.findByText("Already uploaded as CV v3")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Nothing to upload" })).toBeDisabled();
  });

  it("sends Upload new version to that document whatever the file is called", async () => {
    const user = userEvent.setup();
    vi.mocked(documentsApi.uploadVersion).mockResolvedValue({ outcome: "new_version", document: cv });
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Upload new version" }));
    await user.upload(screen.getByLabelText("Choose the new version"), pdf("Updated.pdf"));

    expect(screen.getByText("New version of Fatima Al Mazrouei CV (v3 → v4)")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Upload 1 file" }));
    expect(documentsApi.uploadVersion).toHaveBeenCalledWith(scope, "d1", expect.any(File));
  });

  it("refuses a file over the limit before sending it", async () => {
    const user = userEvent.setup();
    renderPanel();
    await screen.findByText("Fatima Al Mazrouei CV");
    const huge = pdf("Huge.pdf");
    Object.defineProperty(huge, "size", { value: 21 * 1024 * 1024 });

    await user.upload(screen.getByLabelText("Choose files to upload"), huge);

    expect(screen.getByText("Larger than 20 MB")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Nothing to upload" })).toBeDisabled();
  });

  it("offers a version's delete only to whoever may remove it", async () => {
    const user = userEvent.setup();
    renderPanel();
    await user.click(await screen.findByRole("button", { name: "Show 2 versions" }));
    const versions = screen.getByRole("list", { name: "Versions" });
    const [latest, first] = within(versions).getAllByRole("listitem");
    expect(within(latest).getByRole("button", { name: "Delete" })).toBeDisabled();
    expect(within(first).getByRole("button", { name: "Delete" })).toBeEnabled();
    expect(within(first).queryByRole("button", { name: "Preview" })).not.toBeInTheDocument();
  });

  it("never offers Confidential report as a category: only Uncava files one, and one moved in could not leave", async () => {
    const user = userEvent.setup();
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([cv, reference]);
    renderPanel();

    await user.click(await screen.findByRole("button", { name: "More for Reference from Emirates NBD" }));
    const picker = within(screen.getByRole("menu", { name: "Reference from Emirates NBD actions" })).getByRole("group", {
      name: "Category",
    });
    expect(within(picker).getByRole("menuitemradio", { name: "CV" })).toBeInTheDocument();
    expect(within(picker).queryByRole("menuitemradio", { name: "Confidential report" })).not.toBeInTheDocument();
    await user.keyboard("{Escape}");

    await user.upload(screen.getByLabelText("Choose files to upload"), pdf("Board_pack.pdf"));
    const choices = within(screen.getByRole("region", { name: "Ready to upload" })).getByRole("combobox", {
      name: "Category of Board_pack.pdf",
    });
    expect(within(choices).getByRole("option", { name: "Other" })).toBeInTheDocument();
    expect(within(choices).queryByRole("option", { name: "Confidential report" })).not.toBeInTheDocument();
  });

  it("offers no category change on a confidential report, which a CV's place would have the AI read", async () => {
    const user = userEvent.setup();
    const report: PersonDocument = { ...reference, id: "d3", category: "confidential_report", title: "Confidential report" };
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([reference, report]);
    renderPanel();

    await user.click(await screen.findByRole("button", { name: "More for Confidential report" }));
    expect(
      within(screen.getByRole("menu", { name: "Confidential report actions" })).queryByRole("group", { name: "Category" }),
    ).not.toBeInTheDocument();
    await user.keyboard("{Escape}");
    await user.click(screen.getByRole("button", { name: "More for Reference from Emirates NBD" }));
    expect(
      within(screen.getByRole("menu", { name: "Reference from Emirates NBD actions" })).getByRole("group", { name: "Category" }),
    ).toBeInTheDocument();
  });

  it("offers Download as PDF first for a Word document, and never for a PDF", async () => {
    const user = userEvent.setup();
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([cv, reference]);
    renderPanel();

    await user.click(await screen.findByRole("button", { name: "More for Reference from Emirates NBD" }));
    const wordMenu = screen.getByRole("menu", { name: "Reference from Emirates NBD actions" });
    expect(within(wordMenu).getAllByRole("menuitem")[0]).toHaveAccessibleName("Download as PDF");
    await user.keyboard("{Escape}");

    await user.click(screen.getByRole("button", { name: "More for Fatima Al Mazrouei CV" }));
    const pdfMenu = screen.getByRole("menu", { name: "Fatima Al Mazrouei CV actions" });
    expect(within(pdfMenu).queryByRole("menuitem", { name: "Download as PDF" })).not.toBeInTheDocument();
  });

  it("saves the converted PDF under the document's own name", async () => {
    const user = userEvent.setup();
    const converted = new Blob(["%PDF-1.7"], { type: "application/pdf" });
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([reference]);
    vi.mocked(documentsApi.documentPdf).mockResolvedValue(converted);
    renderPanel();

    await user.click(await screen.findByRole("button", { name: "More for Reference from Emirates NBD" }));
    await user.click(screen.getByRole("menuitem", { name: "Download as PDF" }));

    expect(documentsApi.documentPdf).toHaveBeenCalledWith(scope, "d2", "r1");
    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(converted, "Reference_Emirates_NBD.pdf"));
  });

  it("says why when the PDF cannot be made", async () => {
    const user = userEvent.setup();
    vi.mocked(documentsApi.listDocuments).mockResolvedValue([reference]);
    vi.mocked(documentsApi.documentPdf).mockRejectedValue(
      new ApiRequestError({
        code: "DOCUMENT_PDF_UNAVAILABLE",
        detail: "The PDF could not be made just now",
        status: 503,
        correlationId: "c",
      }),
    );
    renderPanel();

    await user.click(await screen.findByRole("button", { name: "More for Reference from Emirates NBD" }));
    await user.click(screen.getByRole("menuitem", { name: "Download as PDF" }));

    expect(
      await screen.findByText("The PDF couldn't be made just now. Try again in a moment, or download the original."),
    ).toBeInTheDocument();
  });
});
