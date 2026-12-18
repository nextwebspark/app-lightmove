import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  applyLanguage,
  currentLanguage,
  languagePage,
  languageReloadPending,
  restoreLanguage,
  showTranslations,
  translationOf,
} from "./languageStore";
import { ENGLISH, PSEUDO } from "./languages";

beforeEach(() => {
  vi.spyOn(languagePage, "reload").mockImplementation(() => undefined);
});

afterEach(() => {
  vi.restoreAllMocks();
  sessionStorage.clear();
  localStorage.clear();
  showTranslations(ENGLISH, {});
});

describe("the language store", () => {
  it("loads the page afresh at once for a person's own choice, remembering it in this browser", () => {
    applyLanguage("de", { now: true });

    expect(languagePage.reload).toHaveBeenCalledOnce();
    expect(localStorage.getItem("lm.language")).toBe("de");
    expect(currentLanguage()).toBe(ENGLISH);
  });

  it("holds a language that arrives with a sign-in for the next navigation, and drops it if English comes back", () => {
    applyLanguage("fr");
    expect(languagePage.reload).not.toHaveBeenCalled();
    expect(languageReloadPending()).toBe(true);

    applyLanguage("en");
    expect(languageReloadPending()).toBe(false);
  });

  it("draws the first paint in the language this browser last showed, with its translations", async () => {
    localStorage.setItem("lm.language", "de");
    await restoreLanguage();

    expect(currentLanguage().code).toBe("de");
    expect(translationOf("errors.RATE_LIMITED")).toBeTruthy();
    expect(document.documentElement.lang).toBe("de");
  });

  it("asks for no further load when the browser keeps nothing, so a refused storage never reloads on every click", () => {
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new Error("refused");
    });
    applyLanguage("de", { now: true });

    expect(languagePage.reload).not.toHaveBeenCalled();
    expect(languageReloadPending()).toBe(false);
  });

  it("shows the pseudo language only in the tab that turned it on, and no account's language replaces it", async () => {
    sessionStorage.setItem("lm.pseudo", "1");
    await restoreLanguage();
    applyLanguage("de", { now: true });

    expect(currentLanguage()).toBe(PSEUDO);
    expect(languagePage.reload).not.toHaveBeenCalled();
  });
});
