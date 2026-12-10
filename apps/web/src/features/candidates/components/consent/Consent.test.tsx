import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ComponentProps, ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui/Toast";
import { ApiRequestError } from "../../../../lib/apiClient";
import { typeInto } from "../../../../test/noteEditor";
import type { CandidatePrivacySettings } from "../../api/candidatePrivacyApi";
import * as poolApi from "../../api/poolApi";
import type { PersonConsent, PersonRecord } from "../../api/types";
import {
  consentChipLabelOf,
  consentChipTitleOf,
  consentProofLineOf,
  consentStateOf,
  NO_CONSENT,
  type ConsentState,
} from "../../lib/consentChoice";
import { AskConsentByEmailDialog, askConsentPersonOf } from "./AskConsentByEmailDialog";
import { ConsentPopup } from "./ConsentPopup";

vi.mock("../../../auth/AuthProvider", () => ({ useAuth: () => ({ user: { workspace: { mode: "AGENCY" } } }) }));
vi.mock("../../lib/useDataProtection", () => ({
  useDataProtection: () => ({ offered: true, isPending: false, candidateNoticeUrl: null }),
}));
vi.mock("../../api/documentsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/documentsApi")>()),
  uploadDocument: vi.fn(),
}));
vi.mock("../../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  recordConsentChoice: vi.fn(),
  getPoolNotes: vi.fn(),
  getPersonHistory: vi.fn(),
  requestConsent: vi.fn(),
  requestConsents: vi.fn(),
}));

const FIRM: CandidatePrivacySettings = {
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  noticeUrl: "https://meridian.example/privacy",
  defaultLawfulBasis: "legitimate_interest",
  readyForNotices: true,
  privacyMode: "consent",
  keepOnFile: true,
  keepOnFileMonths: 36,
  shareWithClient: true,
  marketing: true,
  renewalDaysBefore: 30,
  readyForConsent: true,
  jurisdiction: null,
  consentRequired: false,
  consentRequiredJurisdictions: ["uae", "uae_difc", "uae_adgm"],
  noticeVersion: null,
  trackConsent: true,
  usesStandardNotice: false,
  standardNoticeUrl: "https://app.uncava.test/privacy-notice/0123456789abcdef0123456789abcdef",
};

const DAY = 86_400_000;
const iso = (offsetDays: number) => new Date(Date.now() + offsetDays * DAY).toISOString();

function consent(overrides: Partial<PersonConsent>): PersonConsent {
  return {
    id: "c-1",
    purpose: "keep_on_file",
    projectId: null,
    status: "requested",
    requestedAt: null,
    requestedByName: null,
    requestOpenUntil: null,
    answeredAt: null,
    answeredVia: null,
    validUntil: null,
    clientNamed: false,
    channel: null,
    evidenceDocumentId: null,
    evidenceText: null,
    noticeVersion: null,
    evidenceNoteId: null,
    evidenceDocumentIds: [],
    ...overrides,
  };
}

type Standing = PersonRecord["privacy"]["standing"];

function personWith(consents: PersonConsent[], standing: Partial<Standing> = {}): PersonRecord {
  return {
    personId: "person-1",
    fullName: "Noor Haddad",
    contacts: {
      emails: [{ address: "noor@example.com", kind: "work", verified: true, status: null, source: "manual", foundAt: "" }],
      phones: [],
      emailsLookedUpAt: null,
      phonesLookedUpAt: null,
      source: null,
    },
    doNotContact: null,
    processingRestriction: null,
    privacy: {
      lawfulBasis: "legitimate_interest",
      basisIsDefault: true,
      basisSetByName: null,
      basisSetAt: null,
      notifiedAt: null,
      noticeChannel: null,
      noticeVersion: null,
      currentNoticeVersion: null,
      optedOutAt: null,
      consents,
      consentWarning: false,
      standing: {
        tone: "no_consent",
        reviewFrom: null,
        heldWhileOpen: false,
        choice: "none",
        thisRolePositionIds: [],
        ...standing,
      },
    },
    addedAt: "2026-07-01T10:00:00Z",
    source: "extension",
    positions: [
      { projectId: "p1", positionTitle: "Group CFO", workable: true, positionArchived: false },
      { projectId: "p2", positionTitle: "Head of Treasury", workable: true, positionArchived: false },
    ],
  } as unknown as PersonRecord;
}

function renderWith(ui: ReactNode) {
  return render(
    <MemoryRouter>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>{ui}</ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

const TITLES: Record<string, string> = { p1: "Group CFO", p2: "Head of Treasury" };
const titleOf = (projectId: string) => TITLES[projectId] ?? null;

function renderPopup(overrides: Partial<ComponentProps<typeof ConsentPopup>> = {}) {
  const props: ComponentProps<typeof ConsentPopup> = {
    person: { personId: "person-1", fullName: "Noor Haddad" },
    position: { projectId: "p1", title: "Group CFO", context: "Open" },
    roles: [
      { projectId: "p1", title: "Group CFO", detail: "Open", closed: false },
      { projectId: "p2", title: "Head of Treasury", detail: "Open", closed: false },
    ],
    positionCount: 2,
    state: NO_CONSENT,
    roleTitleOf: titleOf,
    terms: { keepOnFileMonths: 36, renewalDaysBefore: 30, noticeVersion: null },
    replySources: [],
    onClose: vi.fn(),
    ...overrides,
  };
  renderWith(<ConsentPopup {...props} />);
  return props;
}

const answer = (name: RegExp) => screen.getByRole("radio", { name });
const saveButton = () => screen.getByRole("button", { name: "Save" });
const proofBox = () => within(screen.getByRole("group", { name: "Proof" })).findByRole("textbox");

async function writeProof(text: string) {
  await typeInto(await proofBox(), text);
}

function sentBody() {
  return vi.mocked(poolApi.recordConsentChoice).mock.calls[0][1];
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(poolApi.getPersonHistory).mockResolvedValue({ entries: [], truncated: false });
  vi.mocked(poolApi.recordConsentChoice).mockResolvedValue(personWith([]));
});

describe("the consent chip's words", () => {
  const stateOf = (consents: PersonConsent[], standing: Partial<Standing>, projectId: string | null = null) =>
    consentStateOf(personWith(consents, standing).privacy, projectId);
  const label = (state: ConsentState) => consentChipLabelOf(state);

  it("names a yes by what it covers, counting named roles so a long title never widens the header", () => {
    expect(label(stateOf([], { choice: "all_roles" }))).toBe("Consent · all roles");
    expect(label(stateOf([], { choice: "this_role", thisRolePositionIds: ["p1"] }))).toBe("Consent · 1 role");
    expect(label(stateOf([], { choice: "this_role", thisRolePositionIds: ["p1", "p2"] }))).toBe("Consent · 2 roles");
  });

  it("names the roles in the tooltip, counting one the viewer cannot see", () => {
    const state = stateOf([], { choice: "this_role", thisRolePositionIds: ["p1", "p9"] });
    expect(consentChipTitleOf(state, label(state), titleOf)).toMatch(/^Consent · 2 roles only: Group CFO, 1 other role · /);
  });

  it("never reads an ask about another position as asked on this one", () => {
    const asked = consent({ purpose: "mandate", projectId: "p2", requestedAt: iso(-2), requestOpenUntil: iso(28) });
    expect(stateOf([asked], {}, "p1").asked).toBeNull();
    expect(stateOf([asked], {}, "p2").asked).not.toBeNull();
    expect(stateOf([asked], {}).asked).not.toBeNull();
  });

  it("names no answer, a waiting ask, a yes that ended, and a no", () => {
    expect(label(stateOf([], {}))).toBe("No consent");
    expect(label(stateOf([consent({ requestedAt: iso(-2), requestOpenUntil: iso(28) })], {}))).toMatch(
      /^No consent · asked /,
    );
    expect(label(stateOf([consent({ status: "expired", validUntil: iso(-3) })], {}))).toMatch(/^Ended /);
    expect(label(stateOf([], { choice: "declined" }))).toBe("Declined");
  });

  it("says a yes withdrawn by an emailed stop link came by email, never on the consent page", () => {
    const withdrawn = (channel: "email" | "privacy_page") =>
      consentProofLineOf(
        stateOf([consent({ status: "withdrawn", answeredVia: "page", channel, answeredAt: iso(-1) })], {
          choice: "declined",
        }),
      );
    expect(withdrawn("email")).toMatch(/^By email · /);
    expect(withdrawn("privacy_page")).toMatch(/^Answered on the consent page · /);
  });

  it("counts a yes for another role as no consent on this one", () => {
    expect(stateOf([], { choice: "this_role", thisRolePositionIds: ["p2"] }, "p1").kind).toBe("none");
  });
});

describe("the consent popup", () => {
  it("keeps Save off until an answer is chosen and its proof is written", async () => {
    renderPopup();
    expect(saveButton()).toBeDisabled();
    expect(saveButton()).toHaveAttribute("title", "Choose their answer first");
    await userEvent.click(answer(/Yes · all roles/));
    expect(saveButton()).toHaveAttribute("title", "Write what happened, or add a picture or a file");
    await writeProof("Agreed on the call");
    await waitFor(() => expect(saveButton()).toBeEnabled());
  });

  it("records a yes for all roles with its note and an emailed copy once ticked, and names no role", async () => {
    renderPopup();
    await userEvent.click(answer(/Yes · all roles/));
    expect(screen.getByText(/36 months from today; we email them 30 days before/)).toBeInTheDocument();
    await writeProof("Agreed on the call");
    await userEvent.click(screen.getByRole("checkbox", { name: /Email Noor a copy/ }));
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({
      choice: "all_roles",
      emailCopy: true,
      note: { kind: "general", body: "Agreed on the call" },
    });
    expect(sentBody()).not.toHaveProperty("projectIds");
  });

  it("records a yes for this role inside a position, about that position, with no emailed copy unless ticked", async () => {
    renderPopup();
    await userEvent.click(answer(/Yes · this role only/));
    await writeProof("Happy to talk about the CFO role");
    expect(screen.getByRole("checkbox", { name: /Email Noor a copy/ })).toHaveAttribute("aria-checked", "false");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "this_role", projectIds: ["p1"], emailCopy: false });
  });

  it("offers no emailed copy that could never leave, and says why", async () => {
    renderPopup({ copyBlockedBy: "No email on file" });
    await userEvent.click(answer(/Yes · all roles/));
    await writeProof("Agreed on the call");
    const box = screen.getByRole("checkbox", { name: /Email Noor a copy/ });
    expect(box).toBeDisabled();
    expect(box).toHaveAccessibleDescription("No email on file");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "all_roles", emailCopy: false });
  });

  it("outside a position, a yes to some roles sends only the roles ticked", async () => {
    renderPopup({ position: null });
    await userEvent.click(answer(/Yes · only some roles/));
    await writeProof("Only Treasury, please");
    expect(saveButton()).toHaveAttribute("title", "Tick at least one role");
    await userEvent.click(
      within(screen.getByRole("group", { name: "Roles they agreed to" })).getByRole("checkbox", {
        name: /Head of Treasury/,
      }),
    );
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "this_role", projectIds: ["p2"] });
  });

  it("outside a position, Select all ticks every role not already a yes, and says what it adds", async () => {
    const state = consentStateOf(personWith([], { choice: "this_role", thisRolePositionIds: ["p1"] }).privacy);
    renderPopup({
      position: null,
      state,
      positionCount: 4,
      roles: [
        { projectId: "p1", title: "Group CFO", detail: "Open", closed: false },
        { projectId: "p2", title: "Head of Treasury", detail: "Open", closed: false },
        { projectId: "p3", title: "Finance Director", detail: null, closed: true },
      ],
    });
    await userEvent.click(answer(/Yes · only some roles/));
    const picker = screen.getByRole("group", { name: "Roles they agreed to" });
    expect(within(picker).getByRole("checkbox", { name: /Group CFO/ })).toBeDisabled();
    expect(within(picker).getByText("Closed")).toBeInTheDocument();
    expect(within(picker).getByText("1 other position isn't yours to record for.")).toBeInTheDocument();
    await writeProof("Happy for both");
    expect(saveButton()).toHaveAttribute("title", "Tick a role they haven't said yes to yet");
    await userEvent.click(within(picker).getByRole("button", { name: "Select all" }));
    expect(screen.getByText(/Adds Head of Treasury and Finance Director/)).toHaveTextContent(
      "Their yes for Group CFO still runs.",
    );
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "this_role", projectIds: ["p2", "p3"] });
  });

  it("narrowing a yes for all roles names every role that stays, not what it adds", async () => {
    const state = consentStateOf(
      personWith([consent({ status: "given", answeredAt: iso(-10), validUntil: iso(400), channel: "phone" })], {
        choice: "all_roles",
        thisRolePositionIds: ["p1"],
      }).privacy,
    );
    renderPopup({ position: null, state });
    await userEvent.click(answer(/Yes · only some roles/));
    await userEvent.click(
      within(screen.getByRole("group", { name: "Roles they agreed to" })).getByRole("checkbox", {
        name: /Head of Treasury/,
      }),
    );
    expect(
      screen.getByText(
        "Only Group CFO and Head of Treasury, each while its search is open and 12 months after it closes. Their yes for all roles ends.",
      ),
    ).toBeInTheDocument();
  });

  it("offers no yes to some roles when the viewer works on none of their positions", async () => {
    renderPopup({ position: null, roles: [] });
    expect(answer(/Yes · only some roles/)).toHaveAttribute("aria-disabled", "true");
  });

  it("warns before a Declined, and sends no emailed copy with it", async () => {
    renderPopup();
    await userEvent.click(answer(/Declined/));
    expect(screen.getByRole("alert")).toHaveTextContent("Do not contact, everywhere.");
    expect(screen.queryByRole("checkbox", { name: /Email Noor a copy/ })).not.toBeInTheDocument();
    await writeProof("Asked us not to call again");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "declined" });
    expect(sentBody()).not.toHaveProperty("emailCopy");
  });

  it("clears a yes recorded by mistake on this role only, and wants a note saying why", async () => {
    const state = consentStateOf(personWith([], { choice: "this_role", thisRolePositionIds: ["p1"] }).privacy, "p1");
    renderPopup({ state });
    await userEvent.click(answer(/No consent yet/));
    expect(screen.getByText(/Recorded by mistake: their answer goes back to No consent yet/)).toBeInTheDocument();
    expect(screen.queryByRole("radiogroup", { name: "How it happened" })).not.toBeInTheDocument();
    expect(saveButton()).toHaveAttribute("title", "Say what was recorded by mistake");
    await writeProof("Recorded on the wrong person");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({
      choice: "none",
      projectIds: ["p1"],
      note: { kind: "general", body: "Recorded on the wrong person" },
    });
    expect(sentBody().note).not.toHaveProperty("occurredAt");
  });

  it("outside a position, clears only the named roles the viewer works on", async () => {
    const state = consentStateOf(personWith([], { choice: "this_role", thisRolePositionIds: ["p1", "p9"] }).privacy);
    renderPopup({ position: null, state });
    await userEvent.click(answer(/No consent yet/));
    await writeProof("Recorded on the wrong person");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "none", projectIds: ["p1"] });
  });

  it("outside a position, clearing a yes to every role names no position, so each role keeps its own yes", async () => {
    const state = consentStateOf(
      personWith([consent({ status: "given", answeredAt: iso(-10), validUntil: iso(400), channel: "phone" })], {
        choice: "all_roles",
        thisRolePositionIds: ["p2"],
      }).privacy,
    );
    renderPopup({ position: null, state });
    await userEvent.click(answer(/No consent yet/));
    await writeProof("Recorded on the wrong person");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "none" });
    expect(sentBody()).not.toHaveProperty("projectIds");
  });

  it("marks the answer they hold as now, and Renew records a fresh yes for the firm's months", async () => {
    const state = consentStateOf(
      personWith([consent({ status: "given", answeredAt: iso(-100), validUntil: iso(400), channel: "phone" })], {
        choice: "all_roles",
      }).privacy,
    );
    renderPopup({ state });
    expect(answer(/Yes · all roles/)).toHaveTextContent("now");
    await userEvent.click(answer(/Yes · all roles/));
    expect(saveButton()).toHaveAttribute("title", "That is already their answer");
    await userEvent.click(screen.getByRole("button", { name: "Renew" }));
    expect(screen.getByText(/A fresh yes: the 36 months start again today/)).toBeInTheDocument();
    await writeProof("Confirmed again on the call");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "all_roles" });
  });

  it("opens the proof under the answer it proves, never in a window of its own, and folds it again", async () => {
    vi.mocked(poolApi.getPoolNotes).mockResolvedValue([
      {
        id: "n7",
        kind: "whatsapp",
        body: "Yes, keep me on file for any role.",
        format: "markdown",
        pinned: false,
        projectId: null,
        projectTitle: null,
        authorUserId: "u1",
        authorName: "Dana Aboud",
        authorAvatarUrl: null,
        createdAt: iso(-100),
        editedAt: null,
        editedByName: null,
        editable: false,
        lockedAsConsentProof: true,
        consentProof: "all_roles",
      },
    ]);
    const state = consentStateOf(
      personWith(
        [consent({ status: "given", answeredAt: iso(-100), validUntil: iso(400), channel: "message", evidenceNoteId: "n7" })],
        { choice: "all_roles" },
      ).privacy,
    );
    renderPopup({ state });

    await userEvent.click(screen.getByRole("button", { name: "See proof" }));
    const proof = await screen.findByRole("region", { name: "Proof of consent" });
    expect(await within(proof).findByText("Yes, keep me on file for any role.")).toBeInTheDocument();
    expect(within(proof).getByText("Recorded by Dana Aboud")).toBeInTheDocument();
    expect(within(proof).getByText("Locked while the answer stands")).toBeInTheDocument();
    expect(screen.getAllByRole("dialog")).toHaveLength(1);

    await userEvent.click(screen.getByRole("button", { name: "Hide proof" }));
    expect(screen.queryByRole("region", { name: "Proof of consent" })).not.toBeInTheDocument();
  });

  it("a yes to this role only ends their yes for all roles, and says so before Save", async () => {
    const state = consentStateOf(
      personWith([consent({ status: "given", answeredAt: iso(-100), validUntil: iso(400), channel: "phone" })], {
        choice: "all_roles",
      }).privacy,
      "p1",
    );
    renderPopup({ state });
    await userEvent.click(answer(/Yes · this role only/));
    expect(screen.getByText(/Their yes for all roles ends\./)).toBeInTheDocument();
    await writeProof("Only the CFO role from now on");
    await userEvent.click(saveButton());
    await waitFor(() => expect(poolApi.recordConsentChoice).toHaveBeenCalled());
    expect(sentBody()).toMatchObject({ choice: "this_role", projectIds: ["p1"] });
  });

  it("says consent is no longer tracked when the server answers so", async () => {
    vi.mocked(poolApi.recordConsentChoice).mockRejectedValue(
      new ApiRequestError({ code: "CONSENT_REQUESTS_OFF", detail: "", status: 409, correlationId: "c" }),
    );
    renderPopup();
    await userEvent.click(answer(/Yes · all roles/));
    await writeProof("Agreed");
    await userEvent.click(saveButton());
    expect(await screen.findByText(/This workspace no longer tracks consent/)).toBeInTheDocument();
  });

  it("explains a held objection in the shared words", async () => {
    vi.mocked(poolApi.recordConsentChoice).mockRejectedValue(
      new ApiRequestError({ code: "PERSON_OBJECTION_HELD", detail: "", status: 409, correlationId: "c" }),
    );
    renderPopup();
    await userEvent.click(answer(/Yes · all roles/));
    await writeProof("Agreed");
    await userEvent.click(saveButton());
    expect(await screen.findByText(/They objected to being contacted/)).toBeInTheDocument();
  });

  it("puts a note's field error under the composer", async () => {
    vi.mocked(poolApi.recordConsentChoice).mockRejectedValue(
      new ApiRequestError({
        code: "VALIDATION_FAILED",
        detail: "",
        status: 400,
        correlationId: "c",
        fieldErrors: { "note.body": "Keep the note under 20,000 characters" },
      }),
    );
    renderPopup();
    await userEvent.click(answer(/Yes · all roles/));
    await writeProof("Agreed");
    await userEvent.click(saveButton());
    expect(await screen.findByText("Check what is marked below.")).toBeInTheDocument();
    expect(screen.getByText("Keep the note under 20,000 characters")).toBeInTheDocument();
  });
});

describe("Ask by email", () => {
  it("asks one person about the role chosen", async () => {
    vi.mocked(poolApi.requestConsent).mockResolvedValue(personWith([]));
    const person = askConsentPersonOf(personWith([]));
    renderWith(
      <AskConsentByEmailDialog
        target={{ kind: "person", person, projectId: "p1" }}
        firm={FIRM}
        onClose={vi.fn()}
        onSent={vi.fn()}
      />,
    );
    expect(screen.getByLabelText("Consent request preview")).toHaveTextContent(
      "May we consider you for a Group CFO role?",
    );
    await userEvent.click(screen.getByRole("button", { name: "Send request" }));
    await waitFor(() => expect(poolApi.requestConsent).toHaveBeenCalledWith("person-1", "p1"));
  });

  it("names no role when future roles only is chosen", async () => {
    vi.mocked(poolApi.requestConsent).mockResolvedValue(personWith([]));
    const person = askConsentPersonOf(personWith([]));
    renderWith(
      <AskConsentByEmailDialog target={{ kind: "person", person }} firm={FIRM} onClose={vi.fn()} onSent={vi.fn()} />,
    );
    await userEvent.selectOptions(screen.getByRole("combobox", { name: "The role the email asks about" }), "");
    expect(screen.getByLabelText("Consent request preview")).toHaveTextContent(
      "We would keep your details on file for 36 months",
    );
    await userEvent.click(screen.getByRole("button", { name: "Send request" }));
    await waitFor(() => expect(poolApi.requestConsent).toHaveBeenCalledWith("person-1", null));
  });

  it("will not ask someone who already said no", () => {
    const person = askConsentPersonOf(personWith([], { choice: "declined" }));
    renderWith(
      <AskConsentByEmailDialog target={{ kind: "person", person }} firm={FIRM} onClose={vi.fn()} onSent={vi.fn()} />,
    );
    expect(screen.getByRole("button", { name: "Send request" })).toBeDisabled();
    expect(screen.getByRole("alert")).toHaveTextContent("Noor Haddad can't be asked: declined: do not contact.");
  });

  it("asks a selection at once and lists who was skipped", async () => {
    vi.mocked(poolApi.requestConsents).mockResolvedValue({
      sent: 1,
      skipped: [{ personId: "person-2", reason: "already_given" }],
    });
    renderWith(
      <AskConsentByEmailDialog
        target={{
          kind: "selection",
          people: [
            { personId: "person-1", fullName: "Noor Haddad" },
            { personId: "person-2", fullName: "Omar Khalil" },
          ],
        }}
        firm={FIRM}
        onClose={vi.fn()}
        onSent={vi.fn()}
      />,
    );
    await userEvent.click(screen.getByRole("button", { name: "Ask 2 people" }));
    await waitFor(() => expect(poolApi.requestConsents).toHaveBeenCalledWith(["person-1", "person-2"]));
    const skipped = within(await screen.findByRole("list", { name: "Skipped" }));
    expect(skipped.getByText("Omar Khalil")).toBeInTheDocument();
    expect(skipped.getByText("Already agreed to all roles")).toBeInTheDocument();
  });
});
