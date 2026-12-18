import { afterEach, describe, expect, it } from "vitest";
import { applyLanguage, currentLanguage, showPendingLanguage, showTranslations, translationOf } from "./languageStore";
import { ENGLISH, PSEUDO } from "./languages";

afterEach(() => {
  sessionStorage.clear();
  localStorage.clear();
  showPendingLanguage();
  showTranslations(ENGLISH, {});
});

describe("the language store", () => {
  it("holds a language that arrives with a sign-in until the next navigation, and shows a person's own choice at once", async () => {
    await applyLanguage("de");
    expect(currentLanguage().code).toBe("en");

    showPendingLanguage();
    expect(currentLanguage().code).toBe("de");
    expect(translationOf("errors.RATE_LIMITED")).toBeTruthy();
    expect(document.documentElement.lang).toBe("de");
    expect(localStorage.getItem("lm.language")).toBe("de");

    await applyLanguage("fr", { now: true });
    expect(currentLanguage().code).toBe("fr");
  });

  it("lets the latest request win over one still loading", async () => {
    const german = applyLanguage("de");
    const english = applyLanguage("en");
    await Promise.all([german, english]);
    showPendingLanguage();

    expect(currentLanguage().code).toBe("en");
  });

  it("shows the pseudo language only in the tab that turned it on", async () => {
    sessionStorage.setItem("lm.pseudo", "1");
    await applyLanguage("de", { now: true });

    expect(currentLanguage()).toBe(PSEUDO);
    expect(localStorage.getItem("lm.language")).toBeNull();
  });
});
