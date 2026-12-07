import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import * as dataProtectionApi from "../../candidates/api/dataProtectionApi";
import * as contactLookupApi from "../../contactlookup/api/contactLookupApi";
import type { WorkspaceDetail } from "../../workspace/api/types";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import * as dataRetentionApi from "../api/dataRetentionApi";
import * as subprocessorNoticesApi from "../api/subprocessorNoticesApi";
import type { CandidateRetention, RetentionDue, WorkspaceExport } from "../api/dataRetentionApi";
import { saveBlob } from "../../../lib/saveBlob";
import { SettingsDataRetentionPage } from "./SettingsDataRetentionPage";

vi.mock("../../candidates/api/dataProtectionApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/dataProtectionApi")>()),
  getDataProtectionConfig: vi.fn(),
}));
vi.mock("../../contactlookup/api/contactLookupApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../contactlookup/api/contactLookupApi")>()),
  getContactLookupConfig: vi.fn(),
  updateContactLookup: vi.fn(),
}));
vi.mock("../../workspace/api/workspaceApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/workspaceApi")>()),
  workspace: vi.fn(),
  changeAiControls: vi.fn(),
}));
vi.mock("../api/dataRetentionApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/dataRetentionApi")>()),
  getCandidateRetention: vi.fn(),
  putCandidateRetention: vi.fn(),
  getRetentionDue: vi.fn(),
  keepDue: vi.fn(),
  eraseDue: vi.fn(),
  getNeverContactedDue: vi.fn(),
  putNeverContactedAutoErase: vi.fn(),
  eraseNeverContacted: vi.fn(),
  getSuppressions: vi.fn(),
  addSuppression: vi.fn(),
  removeSuppression: vi.fn(),
  getLatestWorkspaceExport: vi.fn(),
  startWorkspaceExport: vi.fn(),
  downloadWorkspaceExport: vi.fn(),
}));
vi.mock("../api/subprocessorNoticesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/subprocessorNoticesApi")>()),
  getSubprocessorChanges: vi.fn(),
  objectToSubprocessorChange: vi.fn(),
}));
vi.mock("../../auth/AuthProvider", () => ({ useAuth: () => ({ user: { workspace: { name: "Al-Futtaim Search" } } }) }));
vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

const AI_ON = { draftAssessments: true, enrichAutomatically: true };
const WORKSPACE = { id: "ws-1", name: "Al-Futtaim Search", aiControls: AI_ON } as WorkspaceDetail;

const TWO_YEARS: CandidateRetention = {
  months: 24,
  chosen: false,
  defaultMonths: 24,
  options: [12, 24, 36, 60],
  neverContactedMonths: 6,
  neverContactedAutoErase: false,
  consentClocks: false,
};

const DUE: RetentionDue = {
  months: 24,
  cutoff: "2024-11-02T00:00:00Z",
  total: 2,
  people: [
    {
      personId: "p1",
      fullName: "Tariq Mahmoud",
      title: "Finance Director",
      employer: "Emaar Industries",
      lastActivityAt: "2024-08-14T10:00:00Z",
      lastActivityKind: "STATUS_CHANGED",
      positions: 1,
      ownerName: "Omar Khalil",
    },
    {
      personId: "p2",
      fullName: "Lina Farouk",
      title: null,
      employer: null,
      lastActivityAt: "2024-06-01T10:00:00Z",
      lastActivityKind: "RETENTION_KEPT",
      positions: 2,
      ownerName: null,
    },
  ],
};

function renderPage(path = "/settings/data") {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <SettingsDataRetentionPage />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("SettingsDataRetentionPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(dataProtectionApi.getDataProtectionConfig).mockResolvedValue({ enabled: true });
    vi.mocked(dataRetentionApi.getCandidateRetention).mockResolvedValue(TWO_YEARS);
    vi.mocked(dataRetentionApi.getRetentionDue).mockResolvedValue(DUE);
    vi.mocked(dataRetentionApi.getNeverContactedDue).mockResolvedValue({
      months: 6,
      cutoff: "2026-06-07T00:00:00Z",
      total: 3,
    });
    vi.mocked(dataRetentionApi.getSuppressions).mockResolvedValue([]);
    vi.mocked(dataRetentionApi.getLatestWorkspaceExport).mockResolvedValue(null);
    vi.mocked(workspaceApi.workspace).mockResolvedValue(WORKSPACE);
    vi.mocked(subprocessorNoticesApi.getSubprocessorChanges).mockResolvedValue([]);
    vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: false, enabled: false, locked: false });
  });

  it("draws only AI on people where the deployment holds the people controls back", async () => {
    vi.mocked(dataProtectionApi.getDataProtectionConfig).mockResolvedValue({ enabled: false });
    renderPage();

    expect(await screen.findByRole("region", { name: "AI on people" })).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Candidate retention" })).not.toBeInTheDocument();
    expect(dataRetentionApi.getCandidateRetention).not.toHaveBeenCalled();
    expect(dataRetentionApi.getSuppressions).not.toHaveBeenCalled();
    expect(await screen.findByRole("region", { name: "Sub-processor changes" })).toBeInTheDocument();
  });

  describe("contact lookup", () => {
    it("draws nothing where the deployment offers no lookup", async () => {
      renderPage();

      expect(await screen.findByRole("region", { name: "AI on people" })).toBeInTheDocument();
      await waitFor(() => expect(contactLookupApi.getContactLookupConfig).toHaveBeenCalled());
      expect(screen.queryByRole("region", { name: "Contact lookup" })).not.toBeInTheDocument();
    });

    it("turns lookup off at once", async () => {
      vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: true, enabled: true, locked: false });
      vi.mocked(contactLookupApi.updateContactLookup).mockResolvedValue({ offered: true, enabled: false, locked: false });
      renderPage();

      const region = await screen.findByRole("region", { name: "Contact lookup" });
      await userEvent.click(within(region).getByRole("switch", { name: "Find email and phone" }));

      await waitFor(() => expect(contactLookupApi.updateContactLookup).toHaveBeenCalledWith(false));
      expect(await within(region).findByRole("switch", { name: "Find email and phone" })).not.toBeChecked();
    });

    it("holds the switch off, and says why, for a jurisdiction the deployment holds off", async () => {
      vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: true, enabled: false, locked: true });
      renderPage();

      const region = await screen.findByRole("region", { name: "Contact lookup" });
      const toggle = within(region).getByRole("switch", { name: "Find email and phone" });
      expect(toggle).not.toBeChecked();
      expect(toggle).toBeDisabled();
      expect(within(region).getByText(/Held off in your jurisdiction/)).toBeInTheDocument();
    });
  });

  describe("AI on people", () => {
    it("turns a switch on at once", async () => {
      const off = { ...AI_ON, draftAssessments: false };
      vi.mocked(workspaceApi.workspace).mockResolvedValue({ ...WORKSPACE, aiControls: off });
      vi.mocked(workspaceApi.changeAiControls).mockResolvedValue({ ...WORKSPACE, aiControls: AI_ON });
      renderPage();

      await userEvent.click(await screen.findByRole("switch", { name: "Draft assessments with AI" }));

      await waitFor(() => expect(workspaceApi.changeAiControls).toHaveBeenCalledWith(AI_ON));
    });

    it("turns a switch off at once, and offers no switch to infer a nationality or a gender", async () => {
      vi.mocked(workspaceApi.changeAiControls).mockResolvedValue({
        ...WORKSPACE,
        aiControls: { ...AI_ON, enrichAutomatically: false },
      });
      renderPage();

      await userEvent.click(await screen.findByRole("switch", { name: "AI-enrich on capture" }));

      await waitFor(() =>
        expect(workspaceApi.changeAiControls).toHaveBeenCalledWith({ ...AI_ON, enrichAutomatically: false }),
      );
      const card = screen.getByRole("region", { name: "AI on people" });
      expect(within(card).getAllByRole("switch")).toHaveLength(2);
      expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    });
  });

  it("links every card to its own section of the public docs", async () => {
    vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: true, enabled: true, locked: false });
    renderPage();

    const learnMore = async (card: string) =>
      within(await screen.findByRole("region", { name: card })).getByRole("link", { name: /Learn more/ });
    expect(await learnMore("AI on people")).toHaveAttribute(
      "href",
      "https://uncava.com/docs/ai/how-uncava-uses-ai#the-ai-on-people-switches-admins",
    );
    expect(await learnMore("Contact lookup")).toHaveAttribute(
      "href",
      "https://uncava.com/docs/privacy/data-and-retention-settings#contact-lookup",
    );
    expect(await learnMore("Candidate retention")).toHaveAttribute(
      "href",
      "https://uncava.com/docs/privacy/data-and-retention-settings#candidate-retention",
    );
    const link = await learnMore("Export workspace data");
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", "noopener noreferrer");
  });

  it("sums up who is due on the card, and lists them in a drawer with when they were last touched", async () => {
    renderPage();

    const card = await screen.findByRole("region", { name: "Candidate retention" });
    expect(await within(card).findByText("2 people")).toBeInTheDocument();
    expect(within(card).getByText("Untouched for 24 months, in no live position.")).toBeInTheDocument();
    expect(screen.queryByRole("table", { name: "Due for deletion" })).not.toBeInTheDocument();

    await userEvent.click(within(card).getByRole("button", { name: "Review" }));
    const drawer = await screen.findByRole("dialog", { name: "Due for deletion" });
    const due = within(drawer).getByRole("table", { name: "Due for deletion" });
    expect(within(due).getByText("Tariq Mahmoud")).toBeInTheDocument();
    expect(within(due).getByText("Finance Director · Emaar Industries")).toBeInTheDocument();
    expect(within(due).getByText(/Kept by an admin · 2 positions, none live · No owner/)).toBeInTheDocument();
    expect(within(due).getByText(/Status changed · 1 position, none live · Omar Khalil/)).toBeInTheDocument();

    await userEvent.click(within(drawer).getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog", { name: "Due for deletion" })).not.toBeInTheDocument();
  });

  it("opens the due list from the address, so a link can land on it", async () => {
    renderPage("/settings/data?list=due");

    expect(await screen.findByRole("dialog", { name: "Due for deletion" })).toBeInTheDocument();
    expect(await screen.findByRole("checkbox", { name: "Select Tariq Mahmoud" })).toBeInTheDocument();
  });

  it("saves a new period", async () => {
    vi.mocked(dataRetentionApi.putCandidateRetention).mockResolvedValue({ ...TWO_YEARS, months: null, chosen: true });
    renderPage();

    const card = await screen.findByRole("region", { name: "Candidate retention" });
    const save = within(card).getByRole("button", { name: "Save changes" });
    expect(save).toBeDisabled();
    expect(within(card).getByText("Nobody is deleted without your review.")).toBeInTheDocument();
    await userEvent.selectOptions(within(card).getByRole("combobox", { name: "Retention period" }), "never");
    expect(within(card).getByText("Retention is off: candidates stay until someone deletes them.")).toBeInTheDocument();
    await userEvent.click(save);

    await waitFor(() => expect(dataRetentionApi.putCandidateRetention).toHaveBeenCalledWith(null));
  });

  it("says in consent mode that each person's consent sets their clock", async () => {
    vi.mocked(dataRetentionApi.getCandidateRetention).mockResolvedValue({ ...TWO_YEARS, consentClocks: true });
    renderPage();

    const card = await screen.findByRole("region", { name: "Candidate retention" });
    expect(within(card).getByText("In consent mode each person's consent sets their clock, not this period.")).toBeInTheDocument();
    expect(within(card).queryByText("Nobody is deleted without your review.")).not.toBeInTheDocument();
  });

  it("deletes nobody on its own until an admin switches daily deletion on, and asks before turning it on", async () => {
    vi.mocked(dataRetentionApi.putNeverContactedAutoErase).mockResolvedValue({ ...TWO_YEARS, neverContactedAutoErase: true });
    renderPage();

    const card = await screen.findByRole("region", { name: "Never-contacted candidates" });
    expect(within(card).getByText("Off: nobody is deleted unless you press Delete.")).toBeInTheDocument();
    await userEvent.click(within(card).getByRole("switch", { name: "Delete automatically every day" }));
    expect(dataRetentionApi.putNeverContactedAutoErase).not.toHaveBeenCalled();

    const dialog = await screen.findByRole("dialog", { name: "Delete never-contacted candidates every day?" });
    expect(dialog).toHaveTextContent("Your firm is responsible for this choice.");
    await userEvent.click(within(dialog).getByRole("button", { name: "Turn on daily deletion" }));
    await waitFor(() => expect(dataRetentionApi.putNeverContactedAutoErase).toHaveBeenCalledWith(true));
    expect(await within(card).findByText("On: every night, anyone who matches is deleted permanently.")).toBeInTheDocument();
  });

  it("deletes the never-contacted only once their number is typed back, and never more than that", async () => {
    vi.mocked(dataRetentionApi.eraseNeverContacted).mockResolvedValue({ erased: 3, sendInFlight: 0, remaining: 0 });
    renderPage();

    const card = await screen.findByRole("region", { name: "Never-contacted candidates" });
    expect(await within(card).findByText("3 people match today.")).toBeInTheDocument();
    await userEvent.click(within(card).getByRole("button", { name: "Delete…" }));

    const dialog = await screen.findByRole("dialog", { name: "Delete 3 never-contacted candidates permanently?" });
    const confirm = within(dialog).getByRole("button", { name: "Delete permanently" });
    expect(confirm).toBeDisabled();
    await userEvent.type(within(dialog).getByRole("textbox", { name: "Number of candidates" }), "2");
    expect(confirm).toBeDisabled();
    await userEvent.clear(within(dialog).getByRole("textbox", { name: "Number of candidates" }));
    await userEvent.type(within(dialog).getByRole("textbox", { name: "Number of candidates" }), "3");
    await userEvent.click(confirm);

    await waitFor(() => expect(dataRetentionApi.eraseNeverContacted).toHaveBeenCalledWith(3));
    expect(await screen.findByText("3 candidates deleted permanently")).toBeInTheDocument();
  });

  it("draws no never-contacted card while the rule is off", async () => {
    vi.mocked(dataRetentionApi.getCandidateRetention).mockResolvedValue({ ...TWO_YEARS, neverContactedMonths: null });
    renderPage();
    expect(await screen.findByRole("combobox", { name: "Retention period" })).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Never-contacted candidates" })).not.toBeInTheDocument();
  });

  it("keeps the ticked people, and deletes others only after asking", async () => {
    vi.mocked(dataRetentionApi.keepDue).mockResolvedValue({ kept: 1 });
    vi.mocked(dataRetentionApi.eraseDue).mockResolvedValue({ erased: 1, noLongerDue: 1, sendInFlight: 0 });
    renderPage("/settings/data?list=due");

    const drawer = await screen.findByRole("dialog", { name: "Due for deletion" });
    await userEvent.click(await within(drawer).findByRole("checkbox", { name: "Select Tariq Mahmoud" }));
    await userEvent.click(within(drawer).getByRole("button", { name: "Keep" }));
    await waitFor(() => expect(dataRetentionApi.keepDue).toHaveBeenCalledWith(["p1"]));

    await userEvent.click(await within(drawer).findByRole("checkbox", { name: "Select everyone due" }));
    await userEvent.click(within(drawer).getByRole("button", { name: "Delete selected" }));
    const dialog = await screen.findByRole("dialog", { name: "Delete 2 candidates permanently?" });
    expect(within(dialog).getByText("Tariq Mahmoud and Lina Farouk")).toBeInTheDocument();
    expect(dataRetentionApi.eraseDue).not.toHaveBeenCalled();
    await userEvent.click(within(dialog).getByRole("button", { name: "Delete permanently" }));

    await waitFor(() => expect(dataRetentionApi.eraseDue).toHaveBeenCalledWith(["p1", "p2"]));
    expect(await screen.findByText(/1 candidate deleted permanently · 1 person no longer due kept/)).toBeInTheDocument();
  });

  it("says nobody becomes due while retention is off, and offers no review", async () => {
    vi.mocked(dataRetentionApi.getCandidateRetention).mockResolvedValue({ ...TWO_YEARS, months: null, chosen: true });
    vi.mocked(dataRetentionApi.getRetentionDue).mockResolvedValue({ months: null, cutoff: null, total: 0, people: [] });
    renderPage();

    const card = await screen.findByRole("region", { name: "Candidate retention" });
    expect(await within(card).findByText("Retention is off, so nobody becomes due.")).toBeInTheDocument();
    expect(within(card).queryByRole("button", { name: "Review" })).not.toBeInTheDocument();
  });

  it("adds a profile to the suppression list, refusing a link that names no profile", async () => {
    vi.mocked(dataRetentionApi.addSuppression).mockResolvedValue([]);
    renderPage();

    const card = await screen.findByRole("region", { name: "Candidate retention" });
    expect(await within(card).findByText("No entries")).toBeInTheDocument();
    await userEvent.click(within(card).getByRole("button", { name: "Manage" }));
    const drawer = await screen.findByRole("dialog", { name: "Suppression list" });
    expect(await within(drawer).findByText("Nobody is on the list.")).toBeInTheDocument();
    await userEvent.click(within(drawer).getByRole("button", { name: "Add to suppression list" }));
    const dialog = await screen.findByRole("dialog", { name: "Add to suppression list" });
    const profile = within(dialog).getByPlaceholderText("linkedin.com/in/…");
    await userEvent.type(profile, "linkedin.com/company/acme");
    await userEvent.click(within(dialog).getByRole("button", { name: "Add to list" }));
    expect(within(dialog).getByText("Paste a LinkedIn profile link, such as linkedin.com/in/name")).toBeInTheDocument();
    expect(dataRetentionApi.addSuppression).not.toHaveBeenCalled();

    await userEvent.clear(profile);
    await userEvent.type(profile, "linkedin.com/in/rami-saleh");
    await userEvent.click(within(dialog).getByRole("radio", { name: /Objected/ }));
    await userEvent.click(within(dialog).getByRole("button", { name: "Add to list" }));
    await waitFor(() =>
      expect(dataRetentionApi.addSuppression).toHaveBeenCalledWith({
        linkedinUrl: "linkedin.com/in/rami-saleh",
        email: null,
        reason: "objected",
        note: null,
      }),
    );
  });

  it("asks before lifting an entry an erasure left", async () => {
    vi.mocked(dataRetentionApi.getSuppressions).mockResolvedValue([
      { id: "s1", kind: "linkedin", reason: "erased", note: null, addedBy: null, createdAt: "2026-10-05T10:00:00Z" },
    ]);
    vi.mocked(dataRetentionApi.removeSuppression).mockResolvedValue(undefined);
    renderPage();

    const card = await screen.findByRole("region", { name: "Candidate retention" });
    expect(await within(card).findByText("1 entry")).toBeInTheDocument();
    await userEvent.click(within(card).getByRole("button", { name: "Manage" }));
    const list = await screen.findByRole("table", { name: "Suppression list" });
    await userEvent.click(within(list).getByRole("button", { name: "Remove" }));
    const dialog = await screen.findByRole("dialog", { name: "Remove from the suppression list?" });
    expect(within(dialog).getByText(/came from a permanent deletion/)).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole("button", { name: "Remove" }));
    await waitFor(() => expect(dataRetentionApi.removeSuppression).toHaveBeenCalledWith("s1"));
  });

  describe("export workspace data", () => {
    const BUILDING: WorkspaceExport = {
      id: "e1",
      status: "RUNNING",
      fileName: "al-futtaim-search-export-2026-11-02.zip",
      sizeBytes: null,
      people: null,
      documents: null,
      positions: null,
      requestedAt: "2026-11-02T10:02:00Z",
      requestedByName: "Yara Haddad",
      completedAt: null,
      expiresAt: null,
    };
    const READY: WorkspaceExport = {
      ...BUILDING,
      status: "READY",
      sizeBytes: 1_503_238_554,
      people: 2140,
      documents: 318,
      positions: 12,
      completedAt: "2026-11-02T10:09:00Z",
      expiresAt: new Date(Date.now() + 7 * 86_400_000).toISOString(),
    };

    it("starts an export and says it is building", async () => {
      vi.mocked(dataRetentionApi.startWorkspaceExport).mockResolvedValue(BUILDING);
      renderPage();

      const card = await screen.findByRole("region", { name: "Export workspace data" });
      expect(within(card).getByText(/One zip of everything in Al-Futtaim Search/)).toBeInTheDocument();
      vi.mocked(dataRetentionApi.getLatestWorkspaceExport).mockResolvedValue(BUILDING);
      await userEvent.click(await within(card).findByRole("button", { name: "Start export" }));

      expect(dataRetentionApi.startWorkspaceExport).toHaveBeenCalled();
      expect(await within(card).findByText("Building your export…")).toBeInTheDocument();
      expect(within(card).getByText(/Started by Yara Haddad/)).toBeInTheDocument();
      expect(within(card).getByRole("button", { name: /Exporting/ })).toBeDisabled();
    });

    it("offers a ready export for download with its size and expiry", async () => {
      vi.mocked(dataRetentionApi.getLatestWorkspaceExport).mockResolvedValue(READY);
      const zip = new Blob(["PK"]);
      vi.mocked(dataRetentionApi.downloadWorkspaceExport).mockResolvedValue(zip);
      renderPage();

      const card = await screen.findByRole("region", { name: "Export workspace data" });
      expect(await within(card).findByText("al-futtaim-search-export-2026-11-02.zip")).toBeInTheDocument();
      expect(within(card).getByText(/1\.4 GB · built .* by Yara Haddad/)).toBeInTheDocument();
      expect(within(card).getByText("expires in 7 days")).toBeInTheDocument();
      expect(within(card).queryByRole("button", { name: "Start export" })).not.toBeInTheDocument();

      await userEvent.click(within(card).getByRole("button", { name: "Download" }));
      await waitFor(() => expect(saveBlob).toHaveBeenCalledWith(zip, "al-futtaim-search-export-2026-11-02.zip"));
      expect(within(card).getByRole("button", { name: "Start a new export" })).toBeEnabled();
    });

    it("says when the last export expired, and offers a new one", async () => {
      vi.mocked(dataRetentionApi.getLatestWorkspaceExport).mockResolvedValue({
        ...READY,
        status: "EXPIRED",
        expiresAt: "2026-10-12T10:09:00Z",
      });
      renderPage();

      const card = await screen.findByRole("region", { name: "Export workspace data" });
      expect(await within(card).findByText("The last export expired on 12 Oct 2026 and was deleted.")).toBeInTheDocument();
      expect(within(card).getByRole("button", { name: "Start export" })).toBeEnabled();
    });
  });
});
