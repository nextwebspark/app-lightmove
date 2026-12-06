import { describe, expect, it } from "vitest";
import {
  evidenceContentPathOf,
  evidenceDocumentIdsOf,
  evidencePictureSrcOf,
  holdsEvidence,
  isEvidenceFileSrc,
  isEvidencePictureSrc,
} from "./noteEvidence";
import { parseNoteMarkdown, serializeNoteDoc } from "./noteMarkdown";

const PERSON = "6f1c2a9e-0000-4000-8000-000000000001";
const PICTURE_DOC = "0b5e9f3c-0000-4000-8000-00000000000a";
const FILE_DOC = "0b5e9f3c-0000-4000-8000-00000000000b";
const VERSION = "9d2c7a41-0000-4000-8000-000000000001";
const file = evidenceContentPathOf(PERSON, FILE_DOC, VERSION);
const picture = evidencePictureSrcOf(evidenceContentPathOf(PERSON, PICTURE_DOC, VERSION));
const evidence = { evidence: true };

describe("a consent answer's evidence in a note", () => {
  it("keeps the person's document content route, a picture asking for its preview", () => {
    expect(file).toBe(`/api/v1/candidates/${PERSON}/documents/${FILE_DOC}/versions/${VERSION}/content`);
    expect(picture).toBe(`${file.replace(FILE_DOC, PICTURE_DOC)}?preview=true`);
    expect(isEvidenceFileSrc(file)).toBe(true);
    expect(isEvidencePictureSrc(picture)).toBe(true);
    expect(isEvidencePictureSrc(file)).toBe(false);
    expect(isEvidencePictureSrc("/api/v1/email-images/AbCdEfGh")).toBe(false);
    expect(isEvidenceFileSrc(`${file}/../../photo`)).toBe(false);
  });

  it.each([
    `Agreed on WhatsApp.\n\n![whatsapp.png](${picture})`,
    `Agreed on the call.\n\n[signed-consent.pdf](${file})`,
    `[first.pdf](${file})[second.pdf](${file})`,
    `[Consent \\[final\\].pdf](${file})`,
  ])("reads and writes %j unchanged", (markdown) => {
    expect(serializeNoteDoc(parseNoteMarkdown(markdown, evidence), evidence)).toBe(markdown);
  });

  it("reads a picture as an inline node and a file as a chip node beside the words", () => {
    const doc = parseNoteMarkdown(`Agreed ![scan.png](${picture}) and [letter.pdf](${file})`, evidence);

    expect(doc.content?.[0].content?.map((node) => node.type)).toEqual([
      "text",
      "evidencePicture",
      "text",
      "evidenceFile",
    ]);
    expect(doc.content?.[0].content?.[3].attrs).toMatchObject({ href: file, name: "letter.pdf" });
  });

  it("drops a picture from anywhere else, and leaves any other link an ordinary link", () => {
    const doc = parseNoteMarkdown(
      "![x](https://example.com/x.png) ![y](/api/v1/email-images/AbCd) [site](https://example.com)",
      evidence,
    );

    expect(JSON.stringify(doc)).not.toContain("evidencePicture");
    expect(JSON.stringify(doc)).not.toContain("evidenceFile");
    expect(JSON.stringify(doc)).toContain('"href":"https://example.com"');
  });

  it("names each document a note holds once, in order", () => {
    const markdown = `![a](${picture}) [b](${file}) ![a again](${picture})`;

    expect(evidenceDocumentIdsOf(markdown)).toEqual([PICTURE_DOC, FILE_DOC]);
    expect(holdsEvidence(markdown)).toBe(true);
    expect(holdsEvidence("Agreed on the call.")).toBe(false);
  });
});
