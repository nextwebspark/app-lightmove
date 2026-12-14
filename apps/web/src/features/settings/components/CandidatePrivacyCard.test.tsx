import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import type { CandidatePrivacySettings } from "../../candidates/api/candidatePrivacyApi";
import { CandidatePrivacyCard } from "./CandidatePrivacyCard";

vi.mock("../../candidates/api/candidatePrivacyApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/candidatePrivacyApi")>()),
  putCandidatePrivacy: vi.fn(),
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
  noticeVersion: null,
  trackConsent: false,
  usesStandardNotice: true,
  standardNoticeUrl: "https://app.uncava.test/privacy-notice/0123456789abcdef0123456789abcdef",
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
  noticeVersion: null,
  trackConsent: false,
  usesStandardNotice: false,
  standardNoticeUrl: "https://app.uncava.test/privacy-notice/0123456789abcdef0123456789abcdef",
};

const NAMED: CandidatePrivacySettings = {
  ...UNSET,
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  readyForNotices: true,
};

const TRACKING: CandidatePrivacySettings = { ...SAVED, privacyMode: "consent", readyForConsent: true, trackConsent: true };

function renderCard(saved: CandidatePrivacySettings) {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <CandidatePrivacyCard saved={saved} />
      </ToastProvider>
    </QueryClientProvider>,
  );
}

const trackSwitch = () => screen.getByRole("switch", { name: "Track consent" });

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
    await user.click(screen.getByRole("radio", { name: "Your own notice" }));
    await user.type(screen.getByLabelText(/^Privacy notice link/), "https://meridian.example/privacy");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({
          controllerName: "Meridian Search Partners FZ-LLC",
          privacyContactEmail: "privacy@meridian.example",
          noticeUrl: "https://meridian.example/privacy",
          trackConsent: false,
        }),
      ),
    );
    expect(await screen.findByText("Candidate privacy saved")).toBeInTheDocument();
  });

  it("uses Uncava's standard notice until the firm links its own, and goes back to it by sending no link", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue({
      ...SAVED,
      noticeUrl: null,
      usesStandardNotice: true,
    });
    const user = userEvent.setup();
    const { unmount } = renderCard(NAMED);

    expect(screen.getByRole("radio", { name: "Uncava's standard notice" })).toBeChecked();
    expect(screen.queryByLabelText(/^Privacy notice link/)).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Preview/ })).toHaveAttribute("href", UNSET.standardNoticeUrl);
    expect(screen.queryByText(/to send privacy notices/i)).not.toBeInTheDocument();
    unmount();

    renderCard(SAVED);
    expect(screen.getByRole("radio", { name: "Your own notice" })).toBeChecked();
    await user.click(screen.getByRole("radio", { name: "Uncava's standard notice" }));
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(expect.objectContaining({ noticeUrl: "" })),
    );
  });

  it("asks for the firm's own link, and no choice, where the deployment offers no standard notice", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(NAMED);
    const user = userEvent.setup();
    renderCard({ ...UNSET, usesStandardNotice: false, standardNoticeUrl: null });

    expect(screen.getByText(/privacy contact and notice link to send privacy notices/)).toBeInTheDocument();
    expect(screen.queryByRole("radio")).not.toBeInTheDocument();
    await user.type(screen.getByLabelText(/^Firm's legal name/), "Meridian Search Partners FZ-LLC");
    await user.type(screen.getByLabelText(/^Privacy contact email/), "privacy@meridian.example");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(expect.objectContaining({ noticeUrl: "" })),
    );
    expect(screen.getByLabelText(/^Privacy notice link/)).toBeInTheDocument();
  });

  it("asks for a link once the firm chooses its own notice", async () => {
    const user = userEvent.setup();
    renderCard(NAMED);

    await user.click(screen.getByRole("radio", { name: "Your own notice" }));
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    expect(await screen.findByText("Enter a link starting with https://")).toBeInTheDocument();
    expect(candidatePrivacyApi.putCandidatePrivacy).not.toHaveBeenCalled();
  });

  it("asks only for the firm's name, contact and notice: no jurisdiction, basis, versions or reminder wording", () => {
    renderCard({ ...TRACKING, noticeVersion: "2026-12-13" });

    expect(screen.queryByLabelText(/^Jurisdiction/)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/^Default lawful basis/)).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Publish a new version" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /reminder email/i })).not.toBeInTheDocument();
    expect(screen.getByRole("radio", { name: "Uncava's standard notice" })).toBeEnabled();
    expect(screen.getByLabelText(/^Privacy notice link/)).not.toHaveAttribute("readonly");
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

  it("offers one Track consent switch in place of the mode, the purposes and the ask-again days", () => {
    renderCard(TRACKING);

    expect(trackSwitch()).toBeChecked();
    expect(screen.getAllByRole("switch")).toHaveLength(1);
    const choice = screen.getByRole("group", { name: "Privacy notice" });
    expect(within(choice).getAllByRole("radio")).toHaveLength(2);
    expect(within(choice).getByRole("radio", { name: "Uncava's standard notice" })).toHaveAccessibleDescription(
      "Written for executive search, in your firm's name, from the details on this card.",
    );
    expect(within(choice).getByRole("radio", { name: "Your own notice" })).toBeInTheDocument();
    expect(screen.queryByText("Notices and consent requests")).not.toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Consent requests" })).not.toBeInTheDocument();
    expect(screen.queryByText("Keep my details on file for future roles")).not.toBeInTheDocument();
    expect(screen.queryByText("Career and market updates")).not.toBeInTheDocument();
    expect(screen.queryByRole("combobox", { name: "Valid for" })).not.toBeInTheDocument();
    expect(screen.queryByRole("spinbutton")).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Download consent register" })).toBeInTheDocument();
  });

  it("turns Track consent on and saves it", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(TRACKING);
    const user = userEvent.setup();
    renderCard(SAVED);

    expect(trackSwitch()).not.toBeChecked();
    expect(screen.getByText("Privacy notices still go with every first email.")).toBeInTheDocument();
    expect(screen.queryByRole("combobox", { name: "Consent for all roles lasts" })).not.toBeInTheDocument();

    await user.click(trackSwitch());
    expect(trackSwitch()).toBeChecked();
    expect(
      screen.getByText("Turning it off hides every consent chip, mark and filter. Answers already recorded are kept."),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ trackConsent: true, privacyMode: "consent", keepOnFileMonths: 24 }),
      ),
    );
  });

  it("turns Track consent off and saves it, hiding how long consent lasts", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(SAVED);
    const user = userEvent.setup();
    renderCard(TRACKING);

    expect(trackSwitch()).toBeChecked();
    await user.click(trackSwitch());
    expect(screen.queryByRole("combobox", { name: "Consent for all roles lasts" })).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ trackConsent: false, privacyMode: "notices" }),
      ),
    );
  });

  it("saves how long consent for all roles lasts, and the timing line follows the months chosen", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue({ ...TRACKING, keepOnFileMonths: 36 });
    const user = userEvent.setup();
    renderCard(TRACKING);

    const months = screen.getByRole("combobox", { name: "Consent for all roles lasts" });
    expect(months).toHaveValue("24");
    expect([...(months as HTMLSelectElement).options].map((option) => option.text)).toEqual([
      "12 months",
      "24 months",
      "36 months",
    ]);
    expect(
      screen.getByText(
        "Consent for all roles lasts 24 months from their last yes; for one role, while it is open and 12 months after. We ask again 30 days before all-roles consent ends.",
      ),
    ).toBeInTheDocument();

    await user.selectOptions(months, "36");
    expect(
      screen.getByText(
        "Consent for all roles lasts 36 months from their last yes; for one role, while it is open and 12 months after. We ask again 30 days before all-roles consent ends.",
      ),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ trackConsent: true, keepOnFileMonths: 36 }),
      ),
    );
  });

  it("locks the switch off until the firm's details are saved", () => {
    renderCard(UNSET);

    expect(trackSwitch()).not.toBeChecked();
    expect(trackSwitch()).toBeDisabled();
    expect(screen.getByText("Finish your firm's details above first.")).toBeInTheDocument();
    expect(screen.queryByRole("combobox", { name: "Consent for all roles lasts" })).not.toBeInTheDocument();
  });

  it("keeps a firm already tracking consent tracking while the switch is locked", async () => {
    vi.mocked(candidatePrivacyApi.putCandidatePrivacy).mockResolvedValue(TRACKING);
    const user = userEvent.setup();
    renderCard({ ...UNSET, privacyMode: "consent", trackConsent: true, standardNoticeUrl: null, usesStandardNotice: false });

    expect(trackSwitch()).toBeChecked();
    expect(trackSwitch()).toBeDisabled();

    await user.type(screen.getByLabelText(/^Firm's legal name/), "Meridian Search Partners FZ-LLC");
    await user.type(screen.getByLabelText(/^Privacy contact email/), "privacy@meridian.example");
    await user.type(screen.getByLabelText(/^Privacy notice link/), "https://meridian.example/privacy");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() =>
      expect(candidatePrivacyApi.putCandidatePrivacy).toHaveBeenCalledWith(
        expect.objectContaining({ trackConsent: true, privacyMode: "consent" }),
      ),
    );
  });
});
