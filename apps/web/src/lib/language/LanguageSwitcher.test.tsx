import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { LanguageSwitcher } from "./LanguageSwitcher";
import { currentLanguage, showTranslations } from "./languageStore";
import { ENGLISH } from "./languages";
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

afterEach(() => {
  localStorage.clear();
  showTranslations(ENGLISH, {});
});

describe("LanguageSwitcher", () => {
  it("draws nothing where English is the only language", () => {
    shown = [{ code: "en", name: "English", status: "OFFERED" }];
    const { container } = renderSwitcher();

    expect(container).toBeEmptyDOMElement();
  });

  it("names the language it reads in, and shows a picked one at once, remembered in this browser", async () => {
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

    await waitFor(() => expect(currentLanguage().code).toBe("de"));
    expect(localStorage.getItem("lm.language")).toBe("de");
    expect(await screen.findByRole("button", { name: "Language: Deutsch" })).toBeInTheDocument();
  });
});
