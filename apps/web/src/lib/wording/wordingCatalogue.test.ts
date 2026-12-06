import { describe, expect, it } from "vitest";
import written from "../../../../api/src/main/resources/wording/web.catalogue.json?raw";
import { NEVER_ON_SCREEN } from "./neverOnScreen";
import { cataloguedTexts } from "./wording";

/**
 * The API reads the screens' texts from a catalogue it ships, generated from every wording module here. It must be
 * what these modules say, or the console offers texts no screen draws. Rewrite it with
 *   npm run wording:catalogue
 */
const WORDING_MODULES = ["../../**/wording.ts", "../errorCodes.ts"];
import.meta.glob(["../../**/wording.ts", "../errorCodes.ts"], { eager: true });

const sources = import.meta.glob<string>(["../../**/*.{ts,tsx}", "!../../**/*.test.{ts,tsx}"], {
  query: "?raw",
  import: "default",
  eager: true,
});

const generated = `${JSON.stringify(
  {
    entries: cataloguedTexts().map(({ key, page, area, kind, text, maxLength }) => ({ key, page, area, kind, text, maxLength })),
    neverOnScreen: NEVER_ON_SCREEN,
  },
  null,
  2,
)}\n`;

if (import.meta.env.UPDATE_WORDING_CATALOGUE) {
  // As styleRatchet writes its baseline: Node's fs only here, the path relative to apps/web, where vitest runs.
  const fs = (await import(/* @vite-ignore */ `node:${"fs"}`)) as { writeFileSync: (path: string, data: string) => void };
  fs.writeFileSync("../api/src/main/resources/wording/web.catalogue.json", generated);
}

describe("wording catalogue", () => {
  it("is what the wording modules say", () => {
    if (import.meta.env.UPDATE_WORDING_CATALOGUE) return;
    expect(written, "rerun npm run wording:catalogue").toBe(generated);
  });

  it("reads every module that defines wording, so none draws text the console cannot offer", () => {
    const defining = Object.entries(sources)
      .filter(([path, source]) => path !== "./wording.ts" && source.includes("defineWording("))
      .map(([path]) => path);
    const covered = (path: string) => path.endsWith("/wording.ts") || path === "../errorCodes.ts";
    expect(defining.filter((path) => !covered(path)), `name the file wording.ts, or add it to ${WORDING_MODULES.join(", ")}`).toEqual([]);
    expect(defining.length).toBeGreaterThan(1);
  });

  it("holds the error messages", () => {
    expect(cataloguedTexts().some((text) => text.key === "errors.NOT_FOUND")).toBe(true);
  });

  it("keeps every key within the column the API stores drafts in", () => {
    expect(cataloguedTexts().filter((text) => text.key.length > 160)).toEqual([]);
  });
});
