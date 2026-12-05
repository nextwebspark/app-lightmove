import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import type { CandidatePrivacySettings } from "../../candidates/api/candidatePrivacyApi";
import { CandidatePrivacyCard } from "./CandidatePrivacyCard";

vi.mock("../../auth/AuthProvider", () => ({ useAuth: () => ({ user: { workspace: { mode: "AGENCY" } } }) }));

vi.mock("../api/privacyEmailTemplateApi", () => ({
  RENEWAL_TEMPLATE_KEY: ["privacy-email-templates", "consent_renewal"],
  getRenewalTemplate: vi.fn(() => new Promise(() => {})),
  putRenewalTemplate: vi.fn(),
  resetRenewalTemplate: vi.fn(),
}));

vi.mock("../../candidates/api/candidatePrivacyApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/candidatePrivacyApi")>()),
  putCandidatePrivacy: vi.fn(),
  getNoticeVersions: vi.fn(() => Promise.resolve({ versions: [], toldUnderOlder: 0 })),
}));

const UNSET: CandidatePrivacySettings = {
  controllerName: null,
  privacyContactEmail: null,
  noticeUrl: null,
  defaultLawfulBasis: "legitimate_interest",
  readyForNotices: false,
  privacyMode: "notices",
  keepOnFile: true,
  keepOnFileMonths: 24,
  shareWithClient: true,
  marketing: false,
  renewalDaysBefore: 30,
  readyForConsent: false,
  jurisdiction: null,
  consentRequired: false,
  consentRequiredJurisdictions: ["uae", "uae_difc", "uae_adgm"],
  noticeVersion: null,
};

const SAVED: CandidatePrivacySettings = {
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  noticeUrl: "https://meridian.example/privacy",
  defaultLawfulBasis: "legitimate_interest",
  readyForNotices: true,
  privacyMode: "notices",
  keepOnFile: true,
  keepOnFileMonths: 24,
  shareWithClient: true,
  marketing: false,
  renewalDaysBefore: 30,
  readyForConsent: false,
  jurisdiction: null,
  consentRequired: false,
  consentRequiredJurisdictions: ["uae", "uae_difc", "uae_adgm"],
  noticeVersion: null,
};

function renderCard(saved: CandidatePrivacySettings) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <CandidatePrivacyCard saved={saved} />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe("CandidatePrivacyCard", () => {
  beforeEach(() => vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockReset());

  it("says notices wait for the firm's details, and saves the whole card", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(SAVED);
    const user = userEvent.setup();
    renderCard(UNSET);

    expect(screen.getByText(/to send privacy notices/i)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Save changes" })).toBeDisabled();

    await user.type(screen.getByLabelText(/^Firm's legal name/), "Meridian Search Partners FZ-LLC");
    await user.type(screen.getByLabelText(/^Privacy contact email/), "privacy@meridian.example");
    await user.type(screen.getByLabelText(/^Privacy notice link/), "https://meridian.example/privacy");
    await user.selectOptions(screen.getByLabelText(/^Default lawful basis/), "consent");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({
          controllerName: "Meridian Search Partners FZ-LLC",
          privacyContactEmail: "privacy@meridian.example",
          noticeUrl: "https://meridian.example/privacy",
          defaultLawfulBasis: "consent",
          privacyMode: "notices",
        }),
      ),
    );
    expect(await screen.findByText("Candidate privacy saved")).toBeInTheDocument();
  });

  it("refuses a link that is not https before asking, and shows the server's field error", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockRejectedValueOnce(
      new ApiRequestError({
        code: "VALIDATION_FAILED",
        detail: "Validation failed",
        status: 400,
        correlationId: "c1",
        fieldErrors: { privacyContactEmail: "Enter an email address" },
      }),
    );
    const user = userEvent.setup();
    renderCard(SAVED);

    const link = screen.getByLabelText(/^Privacy notice link/);
    await user.clear(link);
    await user.type(link, "http://meridian.example/privacy");
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    expect(await screen.findByText("Enter a link starting with https://")).toBeInTheDocument();
    expect(candidatePrivacyApi.putCandidatePrivacy).not.toHaveBeenCalled();

    await user.clear(link);
    await user.type(link, "https://meridian.example/notice");
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() => expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText("Enter an email address")).toBeInTheDocument();
  });

  it("refuses an emptied renewal field rather than reading it as never ask again", async () => {
    const user = userEvent.setup();
    renderCard({ ...SAVED, privacyMode: "consent", readyForConsent: true });

    expect(screen.getByText("Asked per position. The client stays unnamed unless you name it.")).toBeInTheDocument();
    await user.clear(screen.getByRole("spinbutton", { name: "Days before consent ends" }));
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    expect(await screen.findByText("Enter 0 to 90 days")).toBeInTheDocument();
    expect(candidatePrivacyApi.putCandidatePrivacy).not.toHaveBeenCalled();
  });

  it("holds consent mode once a UAE jurisdiction is chosen, and leaves the basis to the firm (#1479)", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(SAVED);
    const user = userEvent.setup();
    renderCard(SAVED);

    await user.selectOptions(screen.getByLabelText(/^Jurisdiction/), "uae_difc");

    expect(screen.getByRole("radio", { name: "Notices" })).toBeDisabled();
    expect(screen.getByLabelText(/^Default lawful basis/)).toBeEnabled();
    expect(screen.getByLabelText(/^Default lawful basis/)).toHaveValue("legitimate_interest");
    expect(screen.getByText("Your jurisdiction requires consent requests.")).toBeInTheDocument();
    expect(screen.getByRole("group", { name: "Consent requests" })).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({
          jurisdiction: "uae_difc",
          privacyMode: "consent",
          defaultLawfulBasis: "legitimate_interest",
        }),
      ),
    );
  });

  it("lets a UAE workspace with no details leave for the EU, sending the notices it shows", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(UNSET);
    const user = userEvent.setup();
    renderCard({ ...UNSET, jurisdiction: "uae", consentRequired: true, privacyMode: "consent" });

    await user.selectOptions(screen.getByLabelText(/^Jurisdiction/), "eu");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ jurisdiction: "eu", privacyMode: "notices" }),
      ),
    );
  });

  it("draws a held jurisdiction in consent mode on load, even should its row say notices", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(SAVED);
    const user = userEvent.setup();
    renderCard({ ...SAVED, jurisdiction: "uae", consentRequired: true, privacyMode: "notices" });

    expect(screen.getByRole("radio", { name: "Notices and consent requests" })).toBeChecked();
    await user.type(screen.getByLabelText(/^Firm's legal name/), " Ltd");
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ privacyMode: "consent" }),
      ),
    );
  });

  it("leaves the mode to the firm in a jurisdiction that does not require consent", async () => {
    const user = userEvent.setup();
    renderCard(SAVED);

    await user.selectOptions(screen.getByLabelText(/^Jurisdiction/), "eu");

    expect(screen.getByLabelText(/^Default lawful basis/)).toBeEnabled();
    expect(screen.getByLabelText(/^Default lawful basis/)).toHaveValue("legitimate_interest");
    expect(screen.getByText("Candidates are told you hold their details.")).toBeInTheDocument();
  });

  it("shows the current notice version, the rest behind History, and publishes a new one (#1474)", async () => {
    vi.mocked(candidatePrivacyApi.getNoticeVersions).mockResolvedValueOnce({
      versions: [
        { version: "2026-09", noticeUrl: "https://meridian.example/privacy", publishedAt: "2026-09-10T09:00:00Z", publishedByName: "Leila Haddad", current: true },
        { version: "2026-03", noticeUrl: "https://meridian.example/privacy-old", publishedAt: "2026-03-02T09:00:00Z", publishedByName: null, current: false },
      ],
      toldUnderOlder: 14,
    });
    const publish = vi.spyOn(candidatePrivacyApi, "publishNoticeVersion").mockResolvedValue({
      versions: [{ version: "2026-12", noticeUrl: "https://meridian.example/privacy", publishedAt: "2026-12-01T09:00:00Z", publishedByName: "Leila Haddad", current: true }],
      toldUnderOlder: 15,
    });
    const user = userEvent.setup();
    renderCard(SAVED);

    expect(await screen.findByText(/14 people were told under an older version/)).toBeInTheDocument();
    expect(screen.getByText("2026-09")).toBeInTheDocument();
    expect(screen.queryByText("2026-03")).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "History (2)" }));
    expect(screen.getByText("2026-03")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Publish a new version" }));
    await user.type(screen.getByLabelText(/^Version/), "2026-12");
    await user.click(screen.getByRole("button", { name: "Publish version" }));
    await waitFor(() => expect(publish).toHaveBeenCalledWith("2026-12", "https://meridian.example/privacy"));
  });

  it("locks the mode until the firm's details are saved", () => {
    renderCard(UNSET);

    expect(screen.getByRole("radio", { name: "Notices and consent requests" })).toBeDisabled();
    expect(screen.getByText("Save your firm's details first.")).toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Consent requests" })).not.toBeInTheDocument();
  });

  it("offers the purposes in consent mode, and saves them with the mode", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue({ ...SAVED, privacyMode: "consent" });
    const user = userEvent.setup();
    renderCard(SAVED);

    await user.click(screen.getByRole("radio", { name: "Notices and consent requests" }));
    const purposes = screen.getByRole("group", { name: "Consent requests" });
    expect(purposes).toHaveTextContent("Kept past your retention period until the consent ends.");
    expect(screen.getByRole("switch", { name: "Keep my details on file for future roles" })).toBeChecked();
    expect(screen.getByRole("switch", { name: "Career and market updates" })).not.toBeChecked();
    await user.click(screen.getByRole("switch", { name: "Career and market updates" }));
    await user.selectOptions(screen.getByRole("combobox", { name: "Valid for" }), "36");
    const days = screen.getByRole("spinbutton", { name: "Days before consent ends" });
    await user.clear(days);
    await user.type(days, "0");
    expect(screen.getByText("0 never asks again.")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ privacyMode: "consent", marketing: true, keepOnFileMonths: 36, renewalDaysBefore: 0 }),
      ),
    );
  });

  it("refuses an ask-again period past 90 days before asking", async () => {
    const user = userEvent.setup();
    renderCard({ ...SAVED, privacyMode: "consent" });

    const days = screen.getByRole("spinbutton", { name: "Days before consent ends" });
    await user.clear(days);
    await user.type(days, "120");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    expect(await screen.findByText("Enter 0 to 90 days")).toBeInTheDocument();
    expect(candidatePrivacyApi.putCandidatePrivacy).not.toHaveBeenCalled();
  });
});
