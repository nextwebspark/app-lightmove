import { describe, expect, it } from "vitest";
import type { PersonDocument } from "../../candidates/api/types";
import { attachLineOf, attachmentRowsOf, howAttachedOf, isAttachable, moved } from "./reportAttachments";

function aDocument(id: string, contentType: string, overrides: Partial<PersonDocument> = {}): PersonDocument {
  return {
    id,
    category: "reference",
    title: id,
    primaryCv: false,
    projectId: null,
    projectTitle: null,
    createdBy: "u1",
    createdByName: null,
    createdAt: "2026-11-01T09:00:00Z",
    updatedAt: "2026-11-01T09:00:00Z",
    removable: true,
    versions: [
      {
        id: `${id}-v1`,
        versionNo: 1,
        fileName: `${id}.file`,
        contentType,
        sizeBytes: 10,
        uploadedBy: "u1",
        uploadedByName: null,
        uploadedAt: "2026-11-01T09:00:00Z",
        previewable: false,
        pdfConvertible: contentType.includes("word"),
        removable: true,
      },
    ],
    ...overrides,
  };
}

const pdf = aDocument("pdf", "application/pdf");
const word = aDocument("word", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
const image = aDocument("image", "image/jpeg");
const text = aDocument("text", "text/plain");
const report = aDocument("report", "application/pdf", { category: "confidential_report" });

describe("report attachments", () => {
  it("attaches PDFs, images and what the converter lays out, never text or another report", () => {
    expect([pdf, word, image, text, report].filter(isAttachable)).toEqual([pdf, word, image]);
  });

  it("lists the ticked first, in their order, then the rest", () => {
    expect(attachmentRowsOf([pdf, word, image, text], ["image", "pdf", "gone"])).toEqual([
      { document: image, ticked: true },
      { document: pdf, ticked: true },
      { document: word, ticked: false },
    ]);
  });

  it("moves one along the order, and nowhere past either end", () => {
    expect(moved(["a", "b", "c"], 2, 0)).toEqual(["c", "a", "b"]);
    expect(moved(["a", "b", "c"], 0, -1)).toEqual(["a", "b", "c"]);
    expect(moved(["a", "b", "c"], 2, 3)).toEqual(["a", "b", "c"]);
  });

  it("says how each kind of file goes in, and what the PDF ends up carrying", () => {
    expect(howAttachedOf(pdf)).toBe("v1 · its own pages");
    expect(howAttachedOf(word)).toBe("v1 · its own layout, converted");
    expect(howAttachedOf(image)).toBe("v1 · the image on its own page");
    expect(attachLineOf(1)).toBe("1 document added after the report, in this order");
    expect(attachLineOf(0)).toBe("Nothing attached — the PDF is the report alone");
  });
});
