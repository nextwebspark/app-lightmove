import { describe, expect, it } from "vitest";
import languageJava from "../../../../api/src/main/java/app/lightmove/api/common/language/constant/Language.java?raw";
import { LANGUAGES } from "./languages";

describe("LANGUAGES", () => {
  it("mirrors the server's Language, code, name, format locale and status alike", () => {
    const declared = [
      ...languageJava.matchAll(/^\s+[A-Z]{2}\("([a-z]{2,3})", "([^"]+)", "([^"]+)", LanguageStatus\.([A-Z]+)\)/gm),
    ].map(([, code, ownName, formatLocale, status]) => ({ code, ownName, formatLocale, status }));

    expect(declared.length).toBeGreaterThan(1);
    expect(LANGUAGES).toEqual(declared);
  });
});
