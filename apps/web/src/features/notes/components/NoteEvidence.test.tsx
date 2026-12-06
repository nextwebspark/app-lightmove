import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { requestBlob } from "../../../lib/apiClient";
import { saveBlob } from "../../../lib/saveBlob";
import { editorOf } from "../../../test/noteEditor";
import { evidenceContentPathOf, evidencePictureSrcOf } from "../lib/noteEvidence";
import { NoteEditor, type NoteEvidence, type NoteEvidenceFile } from "./NoteEditor";
import { NoteText } from "./NoteText";

vi.mock("../../../lib/apiClient", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../lib/apiClient")>()),
  requestBlob: vi.fn(),
}));

vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

const PERSON = "6f1c2a9e-0000-4000-8000-000000000001";
const PICTURE_DOC = "0b5e9f3c-0000-4000-8000-00000000000a";
const FILE_DOC = "0b5e9f3c-0000-4000-8000-00000000000b";
const VERSION = "9d2c7a41-0000-4000-8000-000000000001";

const filedPicture: NoteEvidenceFile = {
  documentId: PICTURE_DOC,
  src: evidenceContentPathOf(PERSON, PICTURE_DOC, VERSION),
  name: "whatsapp.png",
  size: 3,
  contentType: "image/png",
};
const filedFile: NoteEvidenceFile = {
  documentId: FILE_DOC,
  src: evidenceContentPathOf(PERSON, FILE_DOC, VERSION),
  name: "signed-consent.pdf",
  size: 3,
  contentType: "application/pdf",
};
const pictureSrc = evidencePictureSrcOf(filedPicture.src);

function evidenceWith(overrides: Partial<NoteEvidence>): NoteEvidence {
  return {
    upload: vi.fn(),
    max: 10,
    onLimit: vi.fn(),
    onError: vi.fn(),
    accept: ".pdf,.png,.jpg",
    onDocumentsChange: vi.fn(),
    ...overrides,
  };
}

function Composer({
  evidence,
  value = "",
  onBody,
}: {
  evidence?: NoteEvidence;
  value?: string;
  onBody: (body: string) => void;
}) {
  const [body, setBody] = useState(value);
  return (
    <NoteEditor
      value={body}
      format="markdown"
      onChange={(next) => {
        setBody(next);
        onBody(next);
      }}
      teammates={null}
      ariaLabel="Consent note"
      evidence={evidence}
    />
  );
}

async function pasteFiles(box: HTMLElement, files: File[]) {
  await act(async () => {
    editorOf(box).commands.focus("end");
  });
  fireEvent.paste(box, { clipboardData: { files, types: ["Files"], getData: () => "" } });
}

beforeEach(() => {
  vi.mocked(requestBlob).mockReset();
  vi.mocked(saveBlob).mockReset();
  window.URL.createObjectURL = vi.fn(() => "blob:local");
  window.URL.revokeObjectURL = vi.fn();
});

describe("a note proving a consent answer, as it is written", () => {
  it("files a pasted picture once, draws it from the file in hand, and reports its document", async () => {
    const upload = vi.fn().mockResolvedValue(filedPicture);
    const evidence = evidenceWith({ upload });
    const onBody = vi.fn();
    render(<Composer evidence={evidence} onBody={onBody} />);
    const box = await screen.findByRole("textbox", { name: "Consent note" });
    const picture = new File(["png"], "whatsapp.png", { type: "image/png" });

    await pasteFiles(box, [picture]);

    await waitFor(() => expect(onBody).toHaveBeenLastCalledWith(`![whatsapp.png](${pictureSrc})`));
    expect(upload).toHaveBeenCalledTimes(1);
    expect(upload).toHaveBeenCalledWith(picture);
    expect(evidence.onDocumentsChange).toHaveBeenLastCalledWith([PICTURE_DOC]);
    expect(within(box).getByRole("img", { name: "whatsapp.png" })).toHaveAttribute("src", "blob:local");
    expect(requestBlob).not.toHaveBeenCalled();
  });

  it("attaches a file as a chip under the words, kept as a link to the person's document", async () => {
    const upload = vi.fn().mockResolvedValue(filedFile);
    const evidence = evidenceWith({ upload });
    const onBody = vi.fn();
    const user = userEvent.setup();
    render(<Composer evidence={evidence} value="Agreed on the call." onBody={onBody} />);
    const box = await screen.findByRole("textbox", { name: "Consent note" });

    expect(screen.getByRole("button", { name: "Attach file" })).toBeInTheDocument();
    await user.upload(
      screen.getByLabelText("File to attach"),
      new File(["pdf"], "signed-consent.pdf", { type: "application/pdf" }),
    );

    await waitFor(() =>
      expect(onBody).toHaveBeenLastCalledWith(`Agreed on the call.\n\n[signed-consent.pdf](${filedFile.src})`),
    );
    expect(within(box).getByText("signed-consent.pdf")).toBeInTheDocument();
    expect(evidence.onDocumentsChange).toHaveBeenLastCalledWith([FILE_DOC]);
  });

  it("refuses one past the most it keeps, before filing it", async () => {
    const upload = vi.fn().mockResolvedValue(filedPicture);
    const evidence = evidenceWith({ upload, max: 1 });
    render(<Composer evidence={evidence} onBody={vi.fn()} />);
    const box = await screen.findByRole("textbox", { name: "Consent note" });

    await pasteFiles(box, [
      new File(["png"], "first.png", { type: "image/png" }),
      new File(["png"], "second.png", { type: "image/png" }),
    ]);

    await waitFor(() => expect(evidence.onLimit).toHaveBeenCalledTimes(1));
    expect(upload).toHaveBeenCalledTimes(1);
  });

  it("offers neither pictures nor files to an ordinary note", async () => {
    render(<Composer onBody={vi.fn()} />);
    await screen.findByRole("textbox", { name: "Consent note" });

    expect(screen.getByRole("button", { name: "Bold" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Insert picture" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Attach file" })).not.toBeInTheDocument();
  });
});

describe("a note proving a consent answer, as it is read", () => {
  function renderNote(body: string) {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    return render(
      <QueryClientProvider client={client}>
        <NoteText body={body} format="markdown" />
      </QueryClientProvider>,
    );
  }

  it("draws its picture through the session, revoking the address when it leaves", async () => {
    vi.mocked(requestBlob).mockResolvedValue(new Blob(["png"], { type: "image/png" }));
    window.URL.createObjectURL = vi.fn(() => "blob:fetched");
    const { unmount } = renderNote(`Agreed on WhatsApp.\n\n![whatsapp.png](${pictureSrc})`);

    expect(await screen.findByRole("img", { name: "whatsapp.png" })).toHaveAttribute("src", "blob:fetched");
    expect(vi.mocked(requestBlob).mock.calls[0][0]).toBe(
      `/candidates/${PERSON}/documents/${PICTURE_DOC}/versions/${VERSION}/content?preview=true`,
    );
    unmount();
    expect(window.URL.revokeObjectURL).toHaveBeenCalledWith("blob:fetched");
  });

  it("downloads its file through the session when the chip is pressed", async () => {
    const bytes = new Blob(["pdf"], { type: "application/octet-stream" });
    vi.mocked(requestBlob).mockResolvedValue(bytes);
    renderNote(`Agreed on the call.\n\n[signed-consent.pdf](${filedFile.src})`);

    await userEvent.click(await screen.findByRole("button", { name: /signed-consent\.pdf/ }));

    await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(bytes, "signed-consent.pdf"));
    expect(vi.mocked(requestBlob).mock.calls[0][0]).toBe(
      `/candidates/${PERSON}/documents/${FILE_DOC}/versions/${VERSION}/content`,
    );
  });

  it("draws no picture from anywhere but the person's documents", async () => {
    renderNote("**Agreed** ![x](https://example.com/x.png) ![y](/api/v1/email-images/AbCdEf)");

    expect((await screen.findByText("Agreed")).tagName).toBe("STRONG");
    expect(screen.queryByRole("img")).not.toBeInTheDocument();
    expect(requestBlob).not.toHaveBeenCalled();
  });
});
