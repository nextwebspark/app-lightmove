import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { aSeededCatalog } from "../../../test/fixtures/pipelineCatalog";
import { aPipelinePage, aPipelineRow } from "../../../test/fixtures/pipelineRows";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import type { CandidatePrivacySettings } from "../../candidates/api/candidatePrivacyApi";
import * as dataProtectionApi from "../../candidates/api/dataProtectionApi";
import * as poolApi from "../../candidates/api/poolApi";
import * as positionConsentApi from "../../candidates/api/positionConsentApi";
import type { PersonRecord, PositionConsentRow } from "../../candidates/api/types";
import * as mailboxApi from "../../outreach/api/mailboxApi";
import type { Project } from "../../projects/api/types";
import * as catalogApi from "../../workspace/api/pipelineApi";
import * as pipelineApi from "../api/pipelineApi";
import type { PipelineRow } from "../api/types";
import { PipelineView } from "./PipelineView";

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({ user: { id: "u1", fullName: "Yara Haddad", avatarUrl: null, workspace: { roles: ["ADMIN"] } } }),
}));
vi.mock("../api/pipelineApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/pipelineApi")>()),
  getPipeline: vi.fn(),
  setClientVisibility: vi.fn(),
}));
vi.mock("../../workspace/api/pipelineApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/pipelineApi")>()),
  pipelineCatalog: vi.fn(),
  exitReasons: vi.fn(),
}));
vi.mock("../../candidates/api/dataProtectionApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/dataProtectionApi")>()),
  getDataProtectionConfig: vi.fn(),
}));
vi.mock("../../candidates/api/candidatePrivacyApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/candidatePrivacyApi")>()),
  getCandidatePrivacy: vi.fn(),
}));
vi.mock("../../candidates/api/positionConsentApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/positionConsentApi")>()),
  getPositionConsents: vi.fn(),
}));
vi.mock("../../candidates/api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../candidates/api/poolApi")>()),
  getPerson: vi.fn(),
}));
vi.mock("../../outreach/api/mailboxApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../outreach/api/mailboxApi")>()),
  getMailbox: vi.fn(),
}));
vi.mock("../../candidates/components/CandidateDrawerById", () => ({ CandidateDrawerById: () => null }));
vi.mock("../../outreach/components/NoteComposerModal", () => ({ NoteComposerModal: () => null }));
// The popup is the Candidates side's, tested there: here, only that it opens on this position.
vi.mock("../../candidates/components/consent/ConsentPopup", () => ({
  ConsentPopup: ({
    person,
    position,
  }: {
    person: { fullName: string };
    position: { title: string; context: string | null } | null;
  }) => (
    <div role="dialog" aria-label={`Consent from ${person.fullName}`}>
      {[position?.title, position?.context].filter(Boolean).join(" · ")}
    </div>
  ),
}));

const project = {
  id: "p1",
  clientId: "c1",
  clientName: "Meridian Energy Group",
  positionTitle: "Chief Financial Officer",
  archivedAt: null,
} as Project;

const FIRM: CandidatePrivacySettings = {
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  noticeUrl: "https://meridian.example/privacy",
  defaultLawfulBasis: "consent",
  readyForNotices: true,
  privacyMode: "consent",
  keepOnFile: true,
  keepOnFileMonths: 24,
  shareWithClient: false,
  marketing: false,
  renewalDaysBefore: 30,
  readyForConsent: true,
  jurisdiction: "eu",
  consentRequired: false,
  consentRequiredJurisdictions: ["uae", "uae_difc", "uae_adgm"],
  noticeVersion: "2026-09",
  trackConsent: true,
  usesStandardNotice: false,
  standardNoticeUrl: "https://app.uncava.test/privacy-notice/0123456789abcdef0123456789abcdef",
};

const rows: PipelineRow[] = [
  aPipelineRow({ candidateId: "a", status: "identified", fullName: "Amal Haddad" }),
  aPipelineRow({ candidateId: "b", status: "researching", fullName: "Bilal Saeed" }),
  aPipelineRow({ candidateId: "c", status: "engaged", fullName: "Carla Mendes" }),
  aPipelineRow({ candidateId: "d", status: "qualified", fullName: "Dina Farouk" }),
  aPipelineRow({ candidateId: "e", status: "identified", fullName: "Elias Nader", clientVisible: false }),
];

function aConsentRow(candidateId: string, overrides: Partial<PositionConsentRow>): PositionConsentRow {
  return {
    candidateId,
    personId: `person-${candidateId}`,
    standing: "none",
    answeredAt: null,
    channel: null,
    endsAt: null,
    noteId: null,
    ...overrides,
  };
}

const consentRows: PositionConsentRow[] = [
  aConsentRow("a", { standing: "all_roles", answeredAt: "2026-09-22T11:20:00Z", channel: "phone", endsAt: "2028-09-22T00:00:00Z", noteId: "n1" }),
  aConsentRow("b", { standing: "this_role", answeredAt: "2026-09-08T15:40:00Z", channel: "message", noteId: "n2" }),
  aConsentRow("c", { standing: "asked", endsAt: "2026-10-19T00:00:00Z" }),
  aConsentRow("d", { standing: "declined", answeredAt: "2026-09-18T11:05:00Z", channel: "email", noteId: "n3" }),
];

function aPerson(row: PipelineRow): PersonRecord {
  return {
    personId: row.personId,
    fullName: row.fullName,
    positions: [],
    privacy: null,
    contacts: { emails: [], phones: [] },
  } as unknown as PersonRecord;
}

function renderBoard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <MemoryRouter initialEntries={["/projects/p1/companies/universe?view=pipeline"]}>
      <QueryClientProvider client={client}>
        <ToastProvider>
          <PipelineView project={project} search="" selectedIds={new Set()} onToggleSelected={() => {}} />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

const card = (name: string) => screen.getByRole("article", { name });
const markOf = (button: HTMLElement) => button.querySelector("[data-mark]")?.getAttribute("data-mark");

describe("Consent inside a position", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(catalogApi.pipelineCatalog).mockResolvedValue(aSeededCatalog());
    vi.mocked(pipelineApi.getPipeline).mockResolvedValue(aPipelinePage(rows));
    vi.mocked(mailboxApi.getMailbox).mockResolvedValue({ offered: false, providers: [], bookingLinkOffered: false, connection: null });
    vi.mocked(dataProtectionApi.getDataProtectionConfig).mockResolvedValue({ enabled: true });
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockResolvedValue(FIRM);
    vi.mocked(positionConsentApi.getPositionConsents).mockResolvedValue({ trackConsent: true, rows: consentRows });
    vi.mocked(poolApi.getPerson).mockImplementation((personId) =>
      Promise.resolve(aPerson(rows.find((row) => row.personId === personId) ?? rows[0])),
    );
  });

  it("draws one mark per card and no words: full, half, an empty ring, and struck red", async () => {
    renderBoard();
    const all = await within(await screen.findByRole("article", { name: "Amal Haddad" })).findByRole("button", {
      name: "Consent: Yes · all roles. Click to change or see the proof",
    });
    expect(markOf(all)).toBe("all");
    expect(markOf(within(card("Bilal Saeed")).getByRole("button", { name: /^Consent: Yes · this role only/ }))).toBe("role");
    expect(
      markOf(within(card("Carla Mendes")).getByRole("button", { name: "Consent: No consent yet. Click to record their answer" })),
    ).toBe("none");
    expect(markOf(within(card("Dina Farouk")).getByRole("button", { name: /^Consent: Declined/ }))).toBe("declined");
    expect(markOf(within(card("Elias Nader")).getByRole("button", { name: /^Consent: No consent yet/ }))).toBe("none");
    expect(within(card("Amal Haddad")).queryByText(/All roles|Consent given|No consent/)).not.toBeInTheDocument();
    expect(positionConsentApi.getPositionConsents).toHaveBeenCalledTimes(1);
  });

  it("says the answer, how, when and what a click does on hover", async () => {
    renderBoard();
    const mark = await within(await screen.findByRole("article", { name: "Bilal Saeed" })).findByRole("button", {
      name: /^Consent: Yes · this role only/,
    });

    await userEvent.hover(mark);
    const tip = within(card("Bilal Saeed")).getByRole("tooltip");
    expect(tip).toHaveTextContent("Yes · this role only");
    expect(tip).toHaveTextContent("In a message");
    expect(tip).toHaveTextContent(/while the Chief Financial Officer search is open, and 12 months after/);
    expect(tip).toHaveTextContent("Click to change or see the proof");

    await userEvent.unhover(mark);
    expect(within(card("Bilal Saeed")).queryByRole("tooltip")).not.toBeInTheDocument();

    await userEvent.hover(within(card("Carla Mendes")).getByRole("button", { name: /^Consent: No consent yet/ }));
    const asked = within(card("Carla Mendes")).getByRole("tooltip");
    expect(asked).toHaveTextContent("Asked by email");
    expect(asked).toHaveTextContent(/Lapses .* if unanswered/);
    expect(asked).toHaveTextContent("Click to record their answer");
  });

  it("opens the consent popup on this position from the mark and from the card's menu", async () => {
    renderBoard();
    const mark = await within(await screen.findByRole("article", { name: "Amal Haddad" })).findByRole("button", {
      name: /^Consent: Yes · all roles/,
    });

    await userEvent.click(mark);
    expect(await screen.findByRole("dialog", { name: "Consent from Amal Haddad" })).toHaveTextContent(
      "Chief Financial Officer · Meridian Energy Group",
    );
    expect(poolApi.getPerson).toHaveBeenCalledWith("person-a", expect.anything());

    await userEvent.click(within(card("Bilal Saeed")).getByRole("button", { name: "Bilal Saeed options" }));
    await userEvent.click(await screen.findByRole("menuitem", { name: "Consent…" }));
    expect(await screen.findByRole("dialog", { name: "Consent from Bilal Saeed" })).toBeInTheDocument();
  });

  it("locks the client-visible eye off for a Declined, and says why", async () => {
    renderBoard();
    await within(await screen.findByRole("article", { name: "Dina Farouk" })).findByRole("button", {
      name: /^Consent: Declined/,
    });

    const declined = card("Dina Farouk");
    const eye = within(declined).getByRole("switch", { name: /Visible to client: Dina Farouk/ });
    expect(eye).toHaveAttribute("aria-disabled", "true");
    expect(eye).toHaveAttribute("aria-checked", "false");
    expect(eye.getAttribute("title")).toMatch(/^They declined on .+\. Declined hides them from every client until an admin undoes it\.$/);
    expect(within(declined).getByText("Hidden from Meridian Energy Group")).toBeInTheDocument();

    await userEvent.click(eye);
    expect(pipelineApi.setClientVisibility).not.toHaveBeenCalled();
  });

  it("names a restriction over a Declined, since an admin lifts it", async () => {
    vi.mocked(pipelineApi.getPipeline).mockResolvedValue(
      aPipelinePage([{ ...rows[3], clientHiddenReason: "processing_restricted" }, ...rows.slice(0, 3)]),
    );
    renderBoard();
    await within(await screen.findByRole("article", { name: "Dina Farouk" })).findByRole("button", {
      name: /^Consent: Declined/,
    });

    expect(
      within(card("Dina Farouk")).getByRole("switch", { name: /Visible to client: Dina Farouk/ }).getAttribute("title"),
    ).toMatch(/Processing is restricted/);
  });

  it("in a UAE workspace, warns before showing someone with no yes, and never refuses", async () => {
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockResolvedValue({ ...FIRM, jurisdiction: "uae", consentRequired: true });
    vi.mocked(pipelineApi.setClientVisibility).mockResolvedValue({ ...rows[4], clientVisible: true });
    renderBoard();
    await within(await screen.findByRole("article", { name: "Elias Nader" })).findByRole("button", {
      name: /^Consent: No consent yet/,
    });

    await userEvent.click(within(card("Elias Nader")).getByRole("switch", { name: "Visible to client: Elias Nader" }));
    const prompt = await screen.findByRole("dialog", { name: "No consent from Elias yet" });
    expect(prompt).toHaveTextContent("Elias Nader hasn't agreed to be put forward for this position.");
    expect(prompt).toHaveTextContent("In the UAE, showing their profile to the business unit needs their yes first.");
    expect(pipelineApi.setClientVisibility).not.toHaveBeenCalled();

    await userEvent.click(within(prompt).getByRole("button", { name: "Show anyway" }));
    await waitFor(() => expect(pipelineApi.setClientVisibility).toHaveBeenCalledWith("p1", "e", true));
  });

  it("in a UAE workspace, Record consent opens the popup on this position", async () => {
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockResolvedValue({ ...FIRM, jurisdiction: "uae", consentRequired: true });
    renderBoard();
    await within(await screen.findByRole("article", { name: "Elias Nader" })).findByRole("button", {
      name: /^Consent: No consent yet/,
    });

    await userEvent.click(within(card("Elias Nader")).getByRole("switch", { name: "Visible to client: Elias Nader" }));
    await userEvent.click(
      within(await screen.findByRole("dialog", { name: "No consent from Elias yet" })).getByRole("button", {
        name: "Record consent",
      }),
    );
    expect(await screen.findByRole("dialog", { name: "Consent from Elias Nader" })).toHaveTextContent(
      "Chief Financial Officer · Meridian Energy Group",
    );
    expect(pipelineApi.setClientVisibility).not.toHaveBeenCalled();
  });

  it("outside the UAE, the switch just turns on", async () => {
    vi.mocked(pipelineApi.setClientVisibility).mockResolvedValue({ ...rows[4], clientVisible: true });
    renderBoard();
    await within(await screen.findByRole("article", { name: "Elias Nader" })).findByRole("button", {
      name: /^Consent: No consent yet/,
    });

    await userEvent.click(within(card("Elias Nader")).getByRole("switch", { name: "Visible to client: Elias Nader" }));
    await waitFor(() => expect(pipelineApi.setClientVisibility).toHaveBeenCalledWith("p1", "e", true));
    expect(screen.queryByRole("dialog", { name: /No consent from/ })).not.toBeInTheDocument();
  });

  it("draws nothing where the firm does not track consent", async () => {
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockResolvedValue({ ...FIRM, trackConsent: false });
    renderBoard();
    await screen.findByRole("article", { name: "Amal Haddad" });
    await waitFor(() => expect(candidatePrivacyApi.getCandidatePrivacy).toHaveBeenCalled());
    await act(async () => {});

    expect(screen.queryByRole("button", { name: /^Consent:/ })).not.toBeInTheDocument();
    expect(positionConsentApi.getPositionConsents).not.toHaveBeenCalled();
  });

  it("a client seat, refused the firm's settings, never reads the consents and sees no mark", async () => {
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockRejectedValue(
      new ApiRequestError({ code: "FORBIDDEN", detail: "", status: 403, correlationId: "c" }),
    );
    renderBoard();
    await screen.findByRole("article", { name: "Amal Haddad" });
    await waitFor(() => expect(candidatePrivacyApi.getCandidatePrivacy).toHaveBeenCalled());
    await act(async () => {});

    expect(screen.queryByRole("button", { name: /^Consent:/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Consent…" })).not.toBeInTheDocument();
    expect(positionConsentApi.getPositionConsents).not.toHaveBeenCalled();
  });
});
