import { act, render, renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { useWording } from "./useWording";
import { defineWording, fillPlaceholders, placeholdersOf, servedText } from "./wording";
import { refreshWording, resetWordingForTests } from "./wordingStore";

const sample = defineWording("test.sample", { page: "Positions", area: "Archive" }, {
  archived: { kind: "toast", text: "{name} archived. It stays in Reports." },
  empty: { kind: "empty-state", text: "No positions yet." },
});

function answer(status: number, body?: unknown, tag?: string): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: tag ? { ETag: tag, "Content-Type": "application/json" } : { "Content-Type": "application/json" },
  });
}

afterEach(() => {
  resetWordingForTests();
  vi.restoreAllMocks();
});

describe("wording", () => {
  it("draws the shipped text, its placeholders filled", () => {
    expect(sample.text("archived", { name: "VP Finance" })).toBe("VP Finance archived. It stays in Reports.");
  });

  it("leaves a placeholder with no value as written", () => {
    expect(fillPlaceholders("{name} archived.", {})).toBe("{name} archived.");
    expect(fillPlaceholders("{constructor} is left alone.", {})).toBe("{constructor} is left alone.");
    expect(placeholdersOf("{b} and {a} and {a}")).toEqual(["a", "b"]);
  });

  it("refuses a second, different text under a key already defined", () => {
    expect(() => defineWording("test.sample", { page: "Positions" }, { empty: { kind: "toast", text: "Something else." } })).toThrow(
      /defined twice/,
    );
  });

  it("an open screen reading at render draws a fetched edit on its next render, not before", async () => {
    function Probe() {
      return <p>{sample.text("empty")}</p>;
    }
    const { rerender, getByText } = render(<Probe />);
    vi.spyOn(globalThis, "fetch").mockResolvedValue(answer(200, { version: 3, texts: { "test.sample.empty": "Nothing yet." } }, '"w3"'));

    await act(() => refreshWording());
    expect(getByText("No positions yet.")).toBeInTheDocument();

    rerender(<Probe />);
    expect(getByText("Nothing yet.")).toBeInTheDocument();
  });

  it("draws a hook's texts again once an edit arrives", async () => {
    const { result } = renderHook(() => useWording(sample, ["empty"]));
    expect(result.current.empty()).toBe("No positions yet.");
    vi.spyOn(globalThis, "fetch").mockResolvedValue(answer(200, { version: 3, texts: { "test.sample.empty": "Nothing yet." } }, '"w3"'));

    await act(() => refreshWording());

    expect(result.current.empty()).toBe("Nothing yet.");
  });

  it("draws a published edit once fetched, and the shipped text when its placeholders differ", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      answer(200, { version: 2, texts: { "test.sample.archived": "{name} is archived.", "test.sample.empty": "None {here}." } }, '"w2"'),
    );
    await refreshWording();

    expect(sample.text("archived", { name: "VP Finance" })).toBe("VP Finance is archived.");
    expect(servedText("test.sample.empty")).toBe("No positions yet.");
  });
});
