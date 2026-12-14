import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiRequestError } from "../../../lib/apiClient";
import * as documentsApi from "../api/documentsApi";
import type { PersonDocumentUpload } from "../api/types";
import { consentEvidenceUploader } from "./consentEvidence";

vi.mock("../api/documentsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof documentsApi>()),
  uploadDocument: vi.fn(),
  listDocuments: vi.fn(),
}));

const PERSON = "6f1c2a9e-0000-4000-8000-000000000001";

function uploaded(documentId: string, fileName: string): PersonDocumentUpload {
  return {
    outcome: "created",
    document: {
      id: documentId,
      category: "consent_evidence",
      title: fileName,
      primaryCv: false,
      projectId: null,
      projectTitle: null,
      createdBy: "u1",
      createdByName: "Yara Haddad",
      createdAt: "2026-12-05T10:30:00Z",
      updatedAt: "2026-12-05T10:30:00Z",
      removable: true,
      versions: [
        {
          id: `${documentId}-v1`,
          versionNo: 1,
          fileName,
          contentType: "image/png",
          sizeBytes: 2048,
          uploadedBy: "u1",
          uploadedByName: "Yara Haddad",
          uploadedAt: "2026-12-05T10:30:00Z",
          previewable: true,
          pdfConvertible: false,
          removable: true,
        },
      ],
    },
  };
}

const duplicateOf = (documentId: string) =>
  new ApiRequestError({
    code: "PERSON_DOCUMENT_DUPLICATE",
    detail: "Already there",
    status: 409,
    correlationId: "ref-1",
    duplicateOf: { documentId, versionNo: 1 },
  });

beforeEach(() => {
  vi.mocked(documentsApi.uploadDocument).mockReset();
  vi.mocked(documentsApi.listDocuments).mockReset();
});

describe("filing a consent answer's evidence", () => {
  it("files each file as a new consent evidence document, kept by its content address", async () => {
    vi.mocked(documentsApi.uploadDocument).mockResolvedValue(uploaded("d1", "whatsapp.png"));
    const file = new File(["png"], "whatsapp.png", { type: "image/png" });

    const filed = await consentEvidenceUploader(PERSON)(file);

    expect(documentsApi.uploadDocument).toHaveBeenCalledWith({ kind: "person", personId: PERSON }, file, {
      category: "consent_evidence",
      asNewDocument: true,
    });
    expect(filed).toEqual({
      documentId: "d1",
      src: `/api/v1/candidates/${PERSON}/documents/d1/versions/d1-v1/content`,
      name: "whatsapp.png",
      size: 2048,
      contentType: "image/png",
    });
  });

  it("answers the same evidence for bytes it already filed, and refuses a duplicate of a document of another kind", async () => {
    const upload = consentEvidenceUploader(PERSON);
    vi.mocked(documentsApi.uploadDocument).mockResolvedValueOnce(uploaded("d1", "whatsapp.png"));
    const first = await upload(new File(["png"], "whatsapp.png", { type: "image/png" }));

    vi.mocked(documentsApi.uploadDocument).mockRejectedValueOnce(duplicateOf("d1"));
    await expect(upload(new File(["png"], "image.png", { type: "image/png" }))).resolves.toEqual(first);
    expect(documentsApi.listDocuments).not.toHaveBeenCalled();

    vi.mocked(documentsApi.listDocuments).mockResolvedValueOnce([
      { ...uploaded("cv-1", "cv.pdf").document, category: "cv" },
    ]);
    vi.mocked(documentsApi.uploadDocument).mockRejectedValueOnce(duplicateOf("cv-1"));
    await expect(upload(new File(["pdf"], "cv.pdf", { type: "application/pdf" }))).rejects.toBeInstanceOf(
      ApiRequestError,
    );
  });

  it("reuses consent evidence an earlier answer filed when the same bytes come again", async () => {
    vi.mocked(documentsApi.listDocuments).mockResolvedValueOnce([uploaded("earlier", "screenshot.png").document]);
    vi.mocked(documentsApi.uploadDocument).mockRejectedValueOnce(duplicateOf("earlier"));

    const filed = await consentEvidenceUploader(PERSON)(new File(["png"], "again.png", { type: "image/png" }));

    expect(documentsApi.listDocuments).toHaveBeenCalledWith({ kind: "person", personId: PERSON });
    expect(filed).toEqual({
      documentId: "earlier",
      src: `/api/v1/candidates/${PERSON}/documents/earlier/versions/earlier-v1/content`,
      name: "screenshot.png",
      size: 2048,
      contentType: "image/png",
    });
  });
});
