import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../../components/ui/Toast";
import { formatInstantDate } from "../../../../lib/datetime";
import type { CandidatePrivacySettings } from "../../api/candidatePrivacyApi";
import * as documentsApi from "../../api/documentsApi";
import * as poolApi from "../../api/poolApi";
import type { PersonConsent, PersonRecord } from "../../api/types";
import { PersonPrivacySection } from "../pool/PersonPrivacySection";
import { RecordConsentDialog } from "./RecordConsentDialog";
import { RequestConsentDialog } from "./RequestConsentDialog";

// An agency workspace, so the client is called a client (useWorkspaceVocabulary).
vi.mock("../../../auth/AuthProvider", () => ({ useAuth: () => ({ user: { workspace: { mode: "AGENCY" } } }) }));
vi.mock("../../api/documentsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/documentsApi")>()),
  uploadDocument: vi.fn(),
}));
vi.mock("../../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  requestConsent: vi.fn(),
  requestConsents: vi.fn(),
  recordConsent: vi.fn(),
}));

const FIRM: CandidatePrivacySettings = {
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  noticeUrl: "https://meridian.example/privacy",
  defaultLawfulBasis: "legitimate_interest",
  readyForNotices: true,
  privacyMode: "consent",
  keepOnFile: true,
  keepOnFileMonths: 24,
  shareWithClient: true,
  marketing: true,
  renewalDaysBefore: 30,
  readyForConsent: true,
  jurisdiction: null,
  consentRequired: false,
  consentRequiredJurisdictions: ["uae", "uae_difc", "uae_adgm"],
  noticeVersion: null,
};

const DAY = 86_400_000;
const iso = (offsetDays: number) => new Date(Date.now() + offsetDays * DAY).toISOString();
const day = (instant: string) => formatInstantDate(instant) ?? "";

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
    ...overrides,
  };
}

function personWith(consents: PersonConsent[], extra: Partial<PersonRecord["privacy"]> = {}): PersonRecord {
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
      standing: { tone: "no_consent", reviewFrom: null, heldWhileOpen: false },
      ...extra,
    },
    addedAt: "2026-07-01T10:00:00Z",
    source: "extension",
    positions: [],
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

describe("the drawer's consent rows", () => {
  it("draws each purpose as it stands, and warns when a Consent basis has nothing given", () => {
    const asked = iso(-2);
    const person = personWith(
      [
        consent({ status: "requested", requestedAt: asked, requestedByName: "Yara Haddad", requestOpenUntil: iso(28) }),
        consent({ id: "c-2", purpose: "marketing", status: "declined", answeredAt: iso(-1), answeredVia: "page" }),
      ],
      { lawfulBasis: "consent", basisIsDefault: false, consentWarning: true, standing: { tone: "no_consent", reviewFrom: null, heldWhileOpen: false } },
    );
    renderWith(
      <PersonPrivacySection
        person={person}
        onChanged={vi.fn()}
        onSendNotice={vi.fn()}
        onMarkNotified={vi.fn()}
        consentFirm={FIRM}
        onAskConsent={vi.fn()}
        onRecordConsent={vi.fn()}
      />,
    );

    const rows = within(screen.getByRole("group", { name: "Consent" }));
    expect(rows.getByRole("note")).toHaveTextContent("No consent recorded.");
    expect(rows.getByText("Keep on file")).toBeInTheDocument();
    expect(rows.getByText("Asked")).toBeInTheDocument();
    expect(rows.getByText(`Asked on ${day(asked)} by Yara Haddad · answer by ${day(iso(28))}`)).toBeInTheDocument();
    expect(rows.getByText("Declined")).toBeInTheDocument();
    expect(rows.getByText(`On ${day(iso(-1))} · on their privacy page`)).toBeInTheDocument();
  });

  it("says a given consent's end, how it was given, and a renewal waiting", () => {
    const until = iso(20);
    const person = personWith([
      consent({
        status: "given",
        answeredAt: iso(-700),
        answeredVia: "by_hand",
        validUntil: until,
        requestedAt: iso(-1),
        requestOpenUntil: iso(29),
      }),
    ]);
    renderWith(
      <PersonPrivacySection
        person={person}
        onChanged={vi.fn()}
        onSendNotice={vi.fn()}
        onMarkNotified={vi.fn()}
        consentFirm={{ ...FIRM, marketing: false }}
      />,
    );

    expect(screen.getByText("Renewal asked")).toBeInTheDocument();
    expect(
      screen.getByText(`Until ${day(until)} · recorded by hand · renewal asked on ${day(iso(-1))}`),
    ).toBeInTheDocument();
    expect(screen.queryByText("Career and market updates")).not.toBeInTheDocument();
  });

  it("draws no consent rows outside consent mode", () => {
    renderWith(
      <PersonPrivacySection person={personWith([])} onChanged={vi.fn()} onSendNotice={vi.fn()} onMarkNotified={vi.fn()} />,
    );
    expect(screen.queryByRole("group", { name: "Consent" })).not.toBeInTheDocument();
  });
});

describe("Ask for consent", () => {
  beforeEach(() => vi.clearAllMocks());

  it("previews the email word for word and sends the purposes ticked", async () => {
    const sent = personWith([]);
    vi.mocked(poolApi.requestConsent).mockResolvedValue(sent);
    const onSent = vi.fn();
    const onClose = vi.fn();
    const user = userEvent.setup();
    renderWith(
      <RequestConsentDialog target={{ kind: "person", person: personWith([]) }} firm={FIRM} onClose={onClose} onSent={onSent} />,
    );

    const preview = within(screen.getByLabelText("Consent request preview"));
    expect(preview.getByText("Meridian Search Partners FZ-LLC would like your permission")).toBeInTheDocument();
    // EmailTemplates.buildConsentRequestEmail's paragraphs, with ConsentWording.askingOf's bullets.
    expect(
      preview.getByText(
        "Meridian Search Partners FZ-LLC holds some of your professional details, which came from your public professional profile. We'd like your permission to:",
      ),
    ).toBeInTheDocument();
    expect(preview.getByText("keep your details on file for future roles, for 24 months")).toBeInTheDocument();
    expect(preview.getByText("send you career and market updates")).toBeInTheDocument();
    expect(preview.getByText(/no decision about you is made by AI alone/)).toBeInTheDocument();
    expect(
      preview.getByText(
        "Each is a separate choice, and you can say no to any of them. If you don't answer, nothing changes.",
      ),
    ).toBeInTheDocument();

    await user.click(screen.getByRole("checkbox", { name: /Career and market updates/ }));
    expect(preview.queryByText("send you career and market updates")).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Send request" }));

    await waitFor(() => expect(poolApi.requestConsent).toHaveBeenCalledWith("person-1", ["keep_on_file"]));
    expect(onSent).toHaveBeenCalledWith(sent);
    expect(onClose).toHaveBeenCalled();
  });

  it("locks a purpose already given and one asked in the last 14 days", () => {
    const until = iso(300);
    const person = personWith([
      consent({ status: "given", answeredAt: iso(-5), validUntil: until, answeredVia: "page" }),
      consent({ id: "c-2", purpose: "marketing", requestedAt: iso(-3), requestOpenUntil: iso(27) }),
    ]);
    renderWith(<RequestConsentDialog target={{ kind: "person", person }} firm={FIRM} onClose={vi.fn()} onSent={vi.fn()} />);

    expect(screen.getByRole("checkbox", { name: /Keep their details on file/ })).toBeDisabled();
    expect(screen.getByText(`Already given, until ${day(until)}`)).toBeInTheDocument();
    expect(screen.getByRole("checkbox", { name: /Career and market updates/ })).toBeDisabled();
    expect(screen.getByText(`Asked on ${day(iso(-3))}. You can ask again from ${day(iso(11))}`)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Send request" })).toBeDisabled();
  });

  it("locks a purpose declined in the last 14 days, though its request has closed", () => {
    const person = personWith([
      consent({ purpose: "marketing", status: "declined", requestedAt: iso(-20), answeredAt: iso(-1), answeredVia: "page" }),
    ]);
    renderWith(<RequestConsentDialog target={{ kind: "person", person }} firm={FIRM} onClose={vi.fn()} onSent={vi.fn()} />);

    expect(screen.getByRole("checkbox", { name: /Career and market updates/ })).toBeDisabled();
    expect(screen.getByText(`Declined on ${day(iso(-1))}. You can ask again from ${day(iso(13))}`)).toBeInTheDocument();
  });

  it("says who a selection skipped and why", async () => {
    vi.mocked(poolApi.requestConsents).mockResolvedValue({
      sent: 1,
      skipped: [{ personId: "p-2", reason: "already_given" }],
    });
    const user = userEvent.setup();
    renderWith(
      <RequestConsentDialog
        target={{
          kind: "selection",
          people: [
            { personId: "p-1", fullName: "Noor Haddad" },
            { personId: "p-2", fullName: "Omar Farouk" },
          ],
        }}
        firm={FIRM}
        onClose={vi.fn()}
        onSent={vi.fn()}
      />,
    );

    await user.click(screen.getByRole("button", { name: "Ask 2 people" }));
    expect(await screen.findByText("1 asked · 1 skipped")).toBeInTheDocument();
    expect(within(screen.getByRole("list", { name: "Skipped" })).getByText("Already agreed")).toBeInTheDocument();
    expect(poolApi.requestConsents).toHaveBeenCalledWith(["p-1", "p-2"], ["keep_on_file", "marketing"]);
  });
});

describe("Record an answer", () => {
  it("records a consent for each position ticked, with how it came, the hour and their words (#1474)", async () => {
    const recorded = personWith([]);
    vi.mocked(poolApi.recordConsent).mockResolvedValue(recorded);
    const onRecorded = vi.fn();
    const user = userEvent.setup();
    const onPosition: PersonRecord = {
      ...personWith([]),
      positions: [
        {
          candidateId: "candidate-1",
          projectId: "project-1",
          positionTitle: "Chief Financial Officer",
          status: "identified",
          addedByUserId: "user-1",
          addedByName: null,
          addedAt: "2026-09-01T09:00:00Z",
          source: "manual",
          workable: true,
        },
      ],
    };
    renderWith(
      <RecordConsentDialog
        person={onPosition}
        keepOnFileMonths={24}
        noticeVersion="2026-09"
        onClose={vi.fn()}
        onRecorded={onRecorded}
      />,
    );

    expect(screen.getByLabelText(/^Purpose/)).toHaveValue("mandate");
    expect(screen.getByText(/Valid while each position is open, then 12 months/)).toBeInTheDocument();
    expect(screen.getByText(/kept with your privacy notice 2026-09/)).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText(/^How they answered/), "meeting");
    await user.click(screen.getByRole("radio", { name: "Their words" }));
    expect(screen.getByRole("button", { name: "Record answer" })).toBeDisabled();
    await user.type(screen.getByLabelText("What they said"), "Happy to be put forward.");
    await user.click(screen.getByRole("button", { name: "Record answer" }));

    await waitFor(() =>
      expect(poolApi.recordConsent).toHaveBeenCalledWith("person-1", {
        purpose: "mandate",
        answer: "given",
        answeredAt: expect.stringMatching(/^\d{4}-\d{2}-\d{2}T/),
        channel: "meeting",
        projectId: undefined,
        projectIds: ["project-1"],
        evidence: { text: "Happy to be put forward." },
      }),
    );
    expect(onRecorded).toHaveBeenCalledWith(recorded);
  });

  it("files the evidence once, and a retry after a refused record reuses it", async () => {
    vi.mocked(documentsApi.uploadDocument).mockClear();
    vi.mocked(poolApi.recordConsent).mockReset();
    vi.mocked(documentsApi.uploadDocument).mockResolvedValue({
      outcome: "created",
      document: { id: "doc-1" } as Awaited<ReturnType<typeof documentsApi.uploadDocument>>["document"],
    });
    vi.mocked(poolApi.recordConsent).mockRejectedValueOnce(new Error("offline")).mockResolvedValueOnce(personWith([]));
    const user = userEvent.setup();
    renderWith(
      <RecordConsentDialog person={personWith([])} keepOnFileMonths={24} noticeVersion={null} onClose={vi.fn()} onRecorded={vi.fn()} />,
    );

    await user.selectOptions(screen.getByLabelText(/^Purpose/), "keep_on_file");
    await user.click(screen.getByRole("radio", { name: "A file" }));
    await user.upload(screen.getByLabelText("Evidence file"), new File(["%PDF"], "consent.pdf", { type: "application/pdf" }));
    await user.click(screen.getByRole("button", { name: "Record answer" }));
    await waitFor(() => expect(poolApi.recordConsent).toHaveBeenCalledTimes(1));
    await user.click(screen.getByRole("button", { name: "Record answer" }));
    await waitFor(() => expect(poolApi.recordConsent).toHaveBeenCalledTimes(2));

    expect(documentsApi.uploadDocument).toHaveBeenCalledTimes(1);
    expect(vi.mocked(poolApi.recordConsent).mock.calls[1][1]).toMatchObject({ evidence: { documentId: "doc-1" } });
  });

  it("records a decline to keep them on file, with nothing attached", async () => {
    vi.mocked(poolApi.recordConsent).mockResolvedValue(personWith([]));
    const user = userEvent.setup();
    renderWith(
      <RecordConsentDialog
        person={personWith([])}
        keepOnFileMonths={24}
        noticeVersion={null}
        onClose={vi.fn()}
        onRecorded={vi.fn()}
      />,
    );

    await user.selectOptions(screen.getByLabelText(/^Purpose/), "keep_on_file");
    expect(screen.getByText(/Valid until/)).toBeInTheDocument();
    await user.click(screen.getByRole("radio", { name: "Declined" }));
    expect(screen.queryByText(/Valid until/)).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Record answer" }));

    await waitFor(() =>
      expect(poolApi.recordConsent).toHaveBeenCalledWith(
        "person-1",
        expect.objectContaining({ purpose: "keep_on_file", answer: "declined", channel: "phone", evidence: undefined }),
      ),
    );
  });
});

