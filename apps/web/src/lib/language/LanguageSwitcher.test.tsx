import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { LanguageSwitcher } from "./LanguageSwitcher";
import { languagePage, showTranslations } from "./languageStore";
import { ENGLISH, languageOf } from "./languages";
import type { ShownLanguage } from "./useShownLanguages";

let shown: ShownLanguage[] = [];
vi.mock("./useShownLanguages", () => ({ useShownLanguages: () => shown }));

function renderSwitcher() {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <LanguageSwitcher />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  vi.spyOn(languagePage, "reload").mockImplementation(() => undefined);
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  showTranslations(ENGLISH, {});
});

describe("LanguageSwitcher", () => {
  it("draws nothing where English is the only language", () => {
    shown = [{ code: "en", name: "English", status: "OFFERED" }];
    const { container } = renderSwitcher();

    expect(container).toBeEmptyDOMElement();
  });

  it("keeps a language this page reads in listed after it is hidden, so the reader can always leave it", async () => {
    shown = [{ code: "en", name: "English", status: "OFFERED" }];
    showTranslations(languageOf("de")!, {});
    const user = userEvent.setup();
    renderSwitcher();

    await user.click(screen.getByRole("button", { name: "Language: Deutsch" }));
    await user.click(screen.getByRole("option", { name: "English" }));

    expect(languagePage.reload).toHaveBeenCalledOnce();
    expect(localStorage.getItem("lm.language")).toBe("en");
  });

  it("names the language it reads in, and loads the page again in a picked one, remembered in this browser", async () => {
    shown = [
      { code: "en", name: "English", status: "OFFERED" },
      { code: "de", name: "Deutsch", status: "OFFERED" },
      { code: "es", name: "Español", status: "BETA" },
    ];
    const user = userEvent.setup();
    renderSwitcher();

    await user.click(screen.getByRole("button", { name: "Language: English" }));
    expect(screen.getByRole("option", { name: "Español Beta" })).toBeInTheDocument();
    await user.click(screen.getByRole("option", { name: "Deutsch" }));

    expect(languagePage.reload).toHaveBeenCalledOnce();
    expect(localStorage.getItem("lm.language")).toBe("de");
  });
});
