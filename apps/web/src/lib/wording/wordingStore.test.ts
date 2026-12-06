import { afterEach, describe, expect, it, vi } from "vitest";
import { editedText, refreshWording, resetWordingForTests, restoreStoredWording, startWordingRefresh, wordingRevision } from "./wordingStore";

const STORAGE_KEY = "lm.wording.v1";

function answer(status: number, body?: unknown, tag?: string): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: tag ? { ETag: tag, "Content-Type": "application/json" } : { "Content-Type": "application/json" },
  });
}

afterEach(() => {
  resetWordingForTests();
  localStorage.clear();
  vi.restoreAllMocks();
});

describe("wording store", () => {
  it("restores this browser's last copy before anything is fetched", () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ tag: '"w3"', version: 3, texts: { "a.b": "Edited." } }));
    restoreStoredWording();
    expect(editedText("a.b")).toBe("Edited.");
  });

  it("drops a stored copy that no longer reads", () => {
    localStorage.setItem(STORAGE_KEY, "not json");
    restoreStoredWording();
    expect(editedText("a.b")).toBeUndefined();
  });

  it("asks with the held tag, keeps the copy on 304, and stores a new one", async () => {
    const fetched = vi
      .spyOn(globalThis, "fetch")
      .mockResolvedValueOnce(answer(200, { version: 2, texts: { "a.b": "First." } }, '"w2"'))
      .mockResolvedValueOnce(answer(304));

    await refreshWording();
    const afterFirst = wordingRevision();
    await refreshWording();

    expect(fetched.mock.calls[1][1]).toMatchObject({ headers: { "If-None-Match": '"w2"' } });
    expect(editedText("a.b")).toBe("First.");
    expect(wordingRevision()).toBe(afterFirst);
    expect(JSON.parse(localStorage.getItem(STORAGE_KEY) ?? "{}")).toMatchObject({ tag: '"w2"', texts: { "a.b": "First." } });
  });

  it("keeps what it holds when the fetch is refused", async () => {
    vi.spyOn(globalThis, "fetch")
      .mockResolvedValueOnce(answer(200, { version: 2, texts: { "a.b": "First." } }, '"w2"'))
      .mockResolvedValueOnce(answer(503));
    await refreshWording();

    await expect(refreshWording()).rejects.toBeTruthy();
    expect(editedText("a.b")).toBe("First.");
  });

  it("runs one fetch at a time, and a call made during it gets one more fetch after it", async () => {
    let release: (response: Response) => void = () => undefined;
    const fetched = vi
      .spyOn(globalThis, "fetch")
      .mockImplementationOnce(() => new Promise<Response>((resolve) => (release = resolve)))
      .mockResolvedValueOnce(answer(200, { version: 3, texts: { "a.b": "Newer." } }, '"w3"'));

    const first = refreshWording();
    const second = refreshWording();
    const third = refreshWording();
    release(answer(200, { version: 2, texts: { "a.b": "Older." } }, '"w2"'));
    await Promise.all([first, second, third]);

    expect(fetched).toHaveBeenCalledTimes(2);
    expect(editedText("a.b")).toBe("Newer.");
  });

  it("does not store a bundle that came without a tag", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValueOnce(answer(200, { version: 2, texts: { "a.b": "Untagged." } }));

    await refreshWording();

    expect(editedText("a.b")).toBe("Untagged.");
    expect(localStorage.getItem(STORAGE_KEY)).toBeNull();
  });

  it("skips the five-minute check while the tab is hidden", async () => {
    vi.useFakeTimers({ toFake: ["setInterval", "clearInterval"] });
    const shown = vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
    const fetched = vi.spyOn(globalThis, "fetch").mockResolvedValue(answer(304));
    const stop = startWordingRefresh();
    await vi.waitFor(() => expect(fetched).toHaveBeenCalledTimes(1));

    vi.advanceTimersByTime(5 * 60 * 1000);
    expect(fetched).toHaveBeenCalledTimes(1);
    shown.mockReturnValue("visible");
    vi.advanceTimersByTime(5 * 60 * 1000);
    await vi.waitFor(() => expect(fetched).toHaveBeenCalledTimes(2));
    stop();
    vi.useRealTimers();
  });

  it("checks again when the tab is shown", async () => {
    const fetched = vi.spyOn(globalThis, "fetch").mockResolvedValue(answer(304));
    const stop = startWordingRefresh();
    await vi.waitFor(() => expect(fetched).toHaveBeenCalledTimes(1));

    document.dispatchEvent(new Event("visibilitychange"));
    await vi.waitFor(() => expect(fetched).toHaveBeenCalledTimes(2));
    stop();
  });
});
