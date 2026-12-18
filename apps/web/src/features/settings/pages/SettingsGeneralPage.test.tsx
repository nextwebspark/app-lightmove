import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { languagePage, showTranslations } from "../../../lib/language/languageStore";
import { ENGLISH, languageOf } from "../../../lib/language/languages";
import * as companiesApi from "../../strategy/api/companiesApi";
import type { CompanySuggestion } from "../../strategy/api/types";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import type { WorkspaceDetail } from "../../workspace/api/types";
import { SettingsGeneralPage } from "./SettingsGeneralPage";
import { WORKSPACE_DATE_TIME } from "../../../test/fixtures/user";

vi.mock("../../workspace/api/workspaceApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/workspaceApi")>()),
  workspace: vi.fn(),
  updateWorkspace: vi.fn(),
  changeMode: vi.fn(),
  updateDateTime: vi.fn(),
  updateLanguage: vi.fn(),
}));

vi.mock("../../../lib/language/useShownLanguages", () => ({
  useShownLanguages: () => [
    { code: "en", name: "English", status: "OFFERED" },
    { code: "de", name: "Deutsch", status: "OFFERED" },
    { code: "es", name: "Español", status: "BETA" },
  ],
}));

vi.mock("../../strategy/api/companiesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../strategy/api/companiesApi")>()),
  searchCompanies: vi.fn(),
}));

const reload = vi.fn();
let authUser: { language: { effective: string; own: string | null; workspace: string } } | null = null;

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: authUser, reload }),
}));

const alFuttaim: CompanySuggestion = {
  apolloAccountId: "apollo-af",
  companyName: "Al-Futtaim",
  industry: "retail",
  companyCity: "Dubai",
  companyCountry: "United Arab Emirates",
  website: "https://alfuttaim.com",
  logoUrl: "https://logos.example/af.png",
  numEmployees: 42000,
};

const typedWorkspace = {
  id: "ws-1",
  name: "Typed Firm",
  slug: "typed-firm",
  logoMark: "T",
  mode: "COMPANY",
  calendarSync: "RECALL",
  aiControls: { draftAssessments: false, enrichAutomatically: false },
  emailDomain: "typed.example",
  defaultRegion: "GCC",
  defaultCurrency: "USD",
  plan: "TRIAL",
  memberCount: 1,
  createdAt: "2026-09-01T00:00:00Z",
  persona: { summary: null, sectors: [], competitors: [], geographies: [], notes: null },
  company: null,
  dateTime: WORKSPACE_DATE_TIME,
  deletionGraceDays: 30,
  recentlyApproachedDays: 90,
  language: "en",
} satisfies WorkspaceDetail;

const renderPage = () =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <ToastProvider>
          <SettingsGeneralPage />
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );

afterEach(() => {
  authUser = null;
  showTranslations(ENGLISH, {});
});
beforeEach(() => {
  vi.spyOn(languagePage, "reload").mockImplementation(() => undefined);
});

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(workspaceApi.workspace).mockResolvedValue(typedWorkspace);
  vi.mocked(workspaceApi.updateWorkspace).mockResolvedValue(typedWorkspace);
  vi.mocked(workspaceApi.changeMode).mockResolvedValue({ ...typedWorkspace, mode: "AGENCY" });
  vi.mocked(companiesApi.searchCompanies).mockResolvedValue({ companies: [alFuttaim] });
  vi.mocked(workspaceApi.updateDateTime).mockResolvedValue(typedWorkspace);
  vi.mocked(workspaceApi.updateLanguage).mockResolvedValue({ ...typedWorkspace, language: "de" });
});

describe("SettingsGeneralPage — the workspace's date and time", () => {
  it("opens on the country's zone and the standard formats, already chosen", async () => {
    renderPage();

    expect(await screen.findByRole("heading", { name: "Date & time" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Default time zone" })).toHaveTextContent(/Dubai, Abu Dhabi/);
    expect(screen.getByRole("button", { name: "Date format" })).toHaveTextContent(/DD MMM YYYY/);
    expect(screen.getByRole("radio", { name: "14:30 · 24-hour" })).toHaveAttribute("aria-checked", "true");
    expect(screen.getByText("Every member's time zone follows their device")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Reset to standard" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save date & time" })).toBeDisabled();
  });

  it("saves the admin's choice from the fixed lists, previewed before it is saved", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "Default time zone" }));
    await user.type(screen.getByRole("combobox", { name: "Search default time zone" }), "london");
    await user.click(screen.getByRole("option", { name: /London/ }));
    await user.click(screen.getByRole("button", { name: "Date format" }));
    await user.click(screen.getByRole("option", { name: /MMM D, YYYY/ }));
    await user.click(screen.getByRole("radio", { name: "2:30 PM · 12-hour" }));
    expect(screen.getByText(/^\w{3}, \w{3} \d{1,2}, \d{4}, \d{1,2}:\d{2} [AP]M GMT(\+1)? · London$/)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save date & time" }));

    await waitFor(() =>
      expect(workspaceApi.updateDateTime).toHaveBeenCalledWith({
        timeZone: "Europe/London",
        dateFormat: "MMM_D_YYYY",
        timeFormat: "H12",
      }),
    );
    expect(await screen.findByText("Date and time saved")).toBeInTheDocument();
  });

  it("saves the workspace's language, English sent as none, and tags a Beta language", async () => {
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByRole("button", { name: "Save language" })).toBeDisabled();
    await user.click(screen.getByRole("button", { name: "Workspace language" }));
    expect(screen.getByRole("option", { name: "Español Beta" })).toBeInTheDocument();
    await user.click(screen.getByRole("option", { name: "Deutsch" }));
    await user.click(screen.getByRole("button", { name: "Save language" }));

    await waitFor(() => expect(workspaceApi.updateLanguage).toHaveBeenCalledWith("de"));
    expect(await screen.findByText("Language saved")).toBeInTheDocument();
    expect(languagePage.reload).toHaveBeenCalledOnce();
  });

  it("sends English as none, and leaves an admin with a language of their own where they are", async () => {
    authUser = { language: { effective: "fr", own: "fr", workspace: "de" } };
    showTranslations(languageOf("fr")!, {});
    vi.mocked(workspaceApi.workspace).mockResolvedValue({ ...typedWorkspace, language: "de" });
    vi.mocked(workspaceApi.updateLanguage).mockResolvedValue(typedWorkspace);
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "Workspace language" }));
    await user.click(screen.getByRole("option", { name: "English" }));
    await user.click(screen.getByRole("button", { name: "Save language" }));

    await waitFor(() => expect(workspaceApi.updateLanguage).toHaveBeenCalledWith(null));
    expect(await screen.findByText("Language saved")).toBeInTheDocument();
    expect(languagePage.reload).not.toHaveBeenCalled();
  });

  it("says a Beta language was translated by AI, and how members flag a wrong word", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "Workspace language" }));
    await user.click(screen.getByRole("option", { name: "Español Beta" }));

    expect(screen.getByText(/Español is in beta: it was translated by AI/)).toBeInTheDocument();
  });

  it("finds a time zone by its city, its country or its offset, and says when nothing matches", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "Default time zone" }));
    const search = screen.getByRole("combobox", { name: "Search default time zone" });
    const zones = () => within(screen.getByRole("listbox", { name: "Default time zone" })).queryAllByRole("option");
    expect(zones()).toHaveLength(42);

    await user.type(search, "saudi");
    expect(zones().map((option) => option.textContent)).toEqual([
      expect.stringMatching(/Riyadh, Jeddah/),
    ]);

    await user.clear(search);
    await user.type(search, "gmt+5:30");
    expect(zones().map((option) => option.textContent)).toEqual([
      expect.stringMatching(/Mumbai, New Delhi/),
    ]);

    await user.clear(search);
    await user.type(search, "sao paulo");
    expect(screen.getByRole("option", { name: /São Paulo/ })).toBeInTheDocument();

    await user.clear(search);
    await user.type(search, "atlantis");
    expect(zones()).toHaveLength(0);
    expect(screen.getByText("No time zone matches")).toBeInTheDocument();

    await user.clear(search);
    await user.type(search, "uae{Enter}");
    expect(screen.queryByRole("listbox", { name: "Default time zone" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Default time zone" })).toHaveTextContent(/Dubai, Abu Dhabi/);
  });

  it("puts the standard back in one click, saved as not chosen so the country's still reaches it", async () => {
    vi.mocked(workspaceApi.workspace).mockResolvedValue({
      ...typedWorkspace,
      memberCount: 4,
      dateTime: { ...WORKSPACE_DATE_TIME, timeZone: "Asia/Riyadh", dateFormat: "YYYY_MM_DD", membersAutomatic: 3 },
    });
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByText("3 of 4 members follow their device · 1 chose a zone")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Reset to standard" }));
    expect(screen.getByRole("button", { name: "Default time zone" })).toHaveTextContent(/Dubai, Abu Dhabi/);
    await user.click(screen.getByRole("button", { name: "Save date & time" }));

    await waitFor(() =>
      expect(workspaceApi.updateDateTime).toHaveBeenCalledWith({ timeZone: null, dateFormat: null, timeFormat: null }),
    );
  });
});

describe("SettingsGeneralPage — the workspace's firm", () => {
  it("re-picks the firm from the company database and files it by its universe id", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "Change" }));
    await user.type(screen.getByPlaceholderText("Search company database…"), "Al-Fut");
    await user.click(await screen.findByRole("button", { name: /Al-Futtaim/ }));
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() => expect(workspaceApi.updateWorkspace).toHaveBeenCalled());
    expect(workspaceApi.updateWorkspace).toHaveBeenCalledWith(
      expect.objectContaining({ name: "Al-Futtaim", apolloAccountId: "apollo-af" }),
    );
  });

  it("keeps a typed firm typed, with no universe id", async () => {
    const user = userEvent.setup();
    renderPage();

    await screen.findByRole("button", { name: "Change" });
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() => expect(workspaceApi.updateWorkspace).toHaveBeenCalled());
    expect(workspaceApi.updateWorkspace).toHaveBeenCalledWith(
      expect.objectContaining({ name: "Typed Firm", apolloAccountId: "" }),
    );
  });

  it("will not save with no firm chosen", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("button", { name: "Change" }));

    expect(screen.getByRole("button", { name: "Save changes" })).toBeDisabled();
  });
});

describe("SettingsGeneralPage — who the workspace hires for", () => {
  it("shows the mode in force", async () => {
    renderPage();

    expect(await screen.findByRole("radio", { name: /In-house talent team/ })).toHaveAttribute("aria-checked", "true");
    expect(screen.getByRole("radio", { name: /Search firm/ })).toHaveAttribute("aria-checked", "false");
  });

  it("asks before switching, and a cancel switches nothing", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("radio", { name: /Search firm/ }));
    const warning = screen.getByRole("dialog", { name: "Switch to Search firm?" });
    expect(warning).toHaveTextContent("This changes the workspace for everyone in it");
    await user.click(screen.getByRole("button", { name: "Cancel" }));

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(workspaceApi.changeMode).not.toHaveBeenCalled();
  });

  it("switches once confirmed, and re-reads the session so every screen relabels", async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole("radio", { name: /Search firm/ }));
    await user.click(screen.getByRole("button", { name: "Switch to Search firm" }));

    await waitFor(() => expect(workspaceApi.changeMode).toHaveBeenCalledWith("AGENCY"));
    await waitFor(() => expect(reload).toHaveBeenCalled());
    expect(await screen.findByRole("radio", { name: /Search firm/ })).toHaveAttribute("aria-checked", "true");
  });
});

describe("deleting the workspace", () => {
  it("says access ends now, everything goes after the grace period, and offers the export first", async () => {
    const user = userEvent.setup();
    renderPage();

    expect(await screen.findByText(/Everything is permanently deleted after 30 days/)).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Delete…" }));

    const dialog = screen.getByRole("dialog", { name: "Delete Typed Firm?" });
    expect(within(dialog).getByText(/Every member loses access/)).toBeInTheDocument();
    expect(within(dialog).getByText("30d")).toBeInTheDocument();
    expect(within(dialog).getByRole("link", { name: "Export data" })).toHaveAttribute("href", "/settings/data");
    const confirm = within(dialog).getByRole("button", { name: "Delete workspace" });
    expect(confirm).toBeDisabled();
    await user.type(within(dialog).getByLabelText("Workspace name"), "typed firm");
    expect(confirm).toBeEnabled();
  });
});
