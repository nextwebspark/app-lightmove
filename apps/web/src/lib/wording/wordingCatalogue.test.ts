import { describe, expect, it } from "vitest";
import written from "../../../../api/src/main/resources/wording/web.catalogue.json?raw";
import { NEVER_ON_SCREEN } from "./neverOnScreen";
import { cataloguedTexts } from "./wording";

/**
 * The API reads the screens' texts from a catalogue it ships, generated from every wording module here. It must be
 * what these modules say, or the console offers texts no screen draws. Rewrite it with
 *   npm run wording:catalogue
 */
import.meta.glob(["../../**/wording.ts", "../errorCodes.ts"], { eager: true });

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

  it("holds the error messages", () => {
    expect(cataloguedTexts().some((text) => text.key === "errors.NOT_FOUND")).toBe(true);
  });

  it("keeps every key within the column the API stores drafts in", () => {
    expect(cataloguedTexts().filter((text) => text.key.length > 160)).toEqual([]);
  });
});
