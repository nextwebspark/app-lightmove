import { afterEach, describe, expect, it, vi } from "vitest";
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
    expect(sample.keyOf("empty")).toBe("test.sample.empty");
  });

  it("leaves a placeholder with no value as written", () => {
    expect(fillPlaceholders("{name} archived.", {})).toBe("{name} archived.");
    expect(placeholdersOf("{b} and {a} and {a}")).toEqual(["a", "b"]);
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
