import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import { useState } from "react";
import userEvent from "@testing-library/user-event";
import { pickStatus } from "../../../test/pickStatus";
import { beforeEach, describe, expect, it, onTestFinished, vi } from "vitest";
import { ToastProvider } from "../../../components/ui/Toast";
import { ApiRequestError } from "../../../lib/apiClient";
import * as contactLookupApi from "../../contactlookup/api/contactLookupApi";
import * as conversationApi from "../../outreach/api/conversationApi";
import * as notetakerApi from "../../outreach/api/notetakerApi";
import type { NotetakerRecording } from "../../outreach/api/notetakerApi";
import * as candidatesApi from "../api/candidatesApi";
import * as personCrmApi from "../api/personCrmApi";
import * as poolApi from "../api/poolApi";
import * as scorecardApi from "../api/scorecardApi";
import type { AssessmentAiDecision, CandidateScorecard } from "../api/scorecardTypes";
import type {
  Candidate,
  CandidateMoveExpectations,
  CandidateTag,
  LookedUpProfile,
  PersonNote,
  ProfileLookupResult,
  PersonRecord,
  PersonTimelineEntry,
} from "../api/types";
import { MemoryRouter } from "react-router-dom";
import { CandidateDrawer } from "./CandidateDrawer";
import { typeInto } from "../../../test/noteEditor";
import type { WorkspaceDetail } from "../../workspace/api/types";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import * as pipelineApi from "../../workspace/api/pipelineApi";
import { aCurrentCatalog } from "../../../test/fixtures/pipelineCatalog";

vi.mock("../../workspace/api/workspaceApi", async (importOriginal) => {
  const actual = await importOriginal<typeof workspaceApi>();
  return { ...actual, workspace: vi.fn(actual.workspace) };
});

vi.mock("../../workspace/api/pipelineApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/pipelineApi")>()),
  exitReasons: vi.fn(),
}));
vi.mock("../api/candidatesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof candidatesApi>()),
  createCandidate: vi.fn(),
  lookUpProfile: vi.fn(),
  updateCandidate: vi.fn(),
  changeCandidateStatus: vi.fn(),
  getBackground: vi.fn(),
  saveBackground: vi.fn(),
}));
vi.mock("../../../lib/countries", () => import("../../../test/countries"));

vi.mock("../api/personCrmApi", async (importOriginal) => ({
  ...(await importOriginal<typeof personCrmApi>()),
  getPersonPositions: vi.fn(),
  getPersonNotes: vi.fn(),
  getPositionHistory: vi.fn(),
  writePersonNote: vi.fn(),
}));

vi.mock("../api/scorecardApi", async (importOriginal) => ({
  ...(await importOriginal<typeof scorecardApi>()),
  getScorecard: vi.fn(),
  saveScorecard: vi.fn(),
  assessWithAi: vi.fn(),
  getAiDecisions: vi.fn(),
}));
vi.mock("../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  getPerson: vi.fn(),
  tagCatalog: vi.fn(),
  untagPerson: vi.fn(),
}));

vi.mock("../../auth/AuthProvider", () => ({
  useAuth: () => ({
    user: { id: "u1", fullName: "Yara Haddad", avatarUrl: null, workspace: { roles: ["ADMIN"], mode: "COMPANY" } },
  }),
}));

vi.mock("../../tasks/api/tasksApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../tasks/api/tasksApi")>()),
  getCandidateTasks: async () => ({ open: [], done: [], doneCount: 0 }),
}));

vi.mock("../../projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../projects/api/projectsApi")>()),
  projects: async () => [],
}));

vi.mock("../../outreach/api/notetakerApi", async (importOriginal) => ({
  ...(await importOriginal<typeof notetakerApi>()),
  getNotetaker: vi.fn(),
}));

vi.mock("../../outreach/api/conversationApi", async (importOriginal) => ({
  ...(await importOriginal<typeof conversationApi>()),
  getConversation: vi.fn(),
}));

// The copilot itself streams a live call; here it only has to say which call it is and report what it holds.
vi.mock("../../outreach/components/copilot/CopilotTab", async () => {
  const { useQueryClient } = await import("@tanstack/react-query");
  const { NOTETAKER_KEY } = await import("../../outreach/api/notetakerApi");
  return {
    CopilotTab: ({ recordingId }: { recordingId: string }) => {
      const queryClient = useQueryClient();
      return (
        <div>
          <p>Copilot of {recordingId}</p>
          <button type="button" onClick={() => void queryClient.invalidateQueries({ queryKey: NOTETAKER_KEY("p1", "c1") })}>
            read the Notetaker again
          </button>
        </div>
      );
    },
  };
});

vi.mock("../../contactlookup/api/contactLookupApi", async (importOriginal) => ({
  // Keys are real; only the calls are mocked.
  ...(await importOriginal<typeof contactLookupApi>()),
  getContactLookupConfig: vi.fn(),
  findEmail: vi.fn(),
  findPhone: vi.fn(),
}));

const UNASKED: CandidateMoveExpectations = {
  expectedBaseSalary: null,
  expectedTotalPackage: null,
  expectedPackageNote: null,
  mobility: null,
  mobilityNote: null,
  availableFrom: null,
};

const yasmin: Candidate = {
  id: "c1",
  triageCompanyId: "co1",
  companyName: "Al Rawabi Dairy",
  fullName: "Yasmin El-Sayed",
  title: "VP Finance",
  seniority: "N-1",
  status: "interested",
  linkedinUrl: null,
  locationCountry: "UAE",
  locationCity: "Dubai",
  yearsExperience: 18,
  aiInferredFields: [],
  summary: null,
  personId: "person-1",
  linkedinUrlLocked: false,
  compensation: {
    currency: "AED",
    baseSalary: 420000,
    bonus: null,
    allowances: null,
    longTermIncentive: null,
    noticePeriod: "3 months",
    allowanceLines: [],
    longTermIncentiveTypes: [],
    expectations: UNASKED,
  },
  career: [{ company: "Regional Foods Co.", title: "Finance Director", period: "2017–2021" }],
  languages: ["English", "Arabic"],
  education: [],
  skills: [],
  source: "manual",
  sourceUrl: null,
  customFields: {},
  addedAt: "2026-08-02T09:00:00Z",
  enrichedAt: null,
  contacts: {
    emails: [
      {
        address: "yasmin@example.com",
        kind: null,
        verified: false,
        status: null,
        source: "manual",
        foundAt: "2026-08-02T09:00:00Z",
      },
    ],
    phones: [],
    emailsLookedUpAt: null,
    phonesLookedUpAt: null,
    source: null,
  },
};

const summarised: Candidate = { ...yasmin, summary: "Group finance lead across GCC consumer goods." };

const renderDrawer = (
  props: Partial<Parameters<typeof CandidateDrawer>[0]> = {},
  Panel: typeof CandidateDrawer = CandidateDrawer,
) =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <ToastProvider>
          <Panel
            open
            projectId="p1"
            candidate={null}
            company={{ triageCompanyId: "co1", companyName: "Al Rawabi Dairy" }}
            customColumns={[]}
            canWrite
            onClose={() => {}}
            onSaved={() => {}}
            {...props}
          />
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );

/** The brief's currency is read beside the grid, so it can land after the panel is already open. */
function BriefArrivesLate(props: Parameters<typeof CandidateDrawer>[0]) {
  const [defaultCurrency, setDefaultCurrency] = useState<string | undefined>(undefined);
  return (
    <>
      <button type="button" onClick={() => setDefaultCurrency("SAR")}>
        brief read
      </button>
      <CandidateDrawer {...props} defaultCurrency={defaultCurrency} />
    </>
  );
}

/** A link to one of the person's notes, followed while their drawer is already open. */
function NoteLinkArrives(props: Parameters<typeof CandidateDrawer>[0]) {
  const [focusNoteId, setFocusNoteId] = useState<string | null>(null);
  return (
    <>
      <button type="button" onClick={() => setFocusNoteId("n1")}>
        follow the link
      </button>
      <CandidateDrawer {...props} focusNoteId={focusNoteId} />
    </>
  );
}

/**
 * What the page does with a save's answer: shows it. The panel renders whatever it is handed, so a
 * test of "the profile now reads as saved" needs a caller that hands the answer back.
 */
function LiveDrawer(props: Parameters<typeof CandidateDrawer>[0]) {
  const [candidate, setCandidate] = useState(props.candidate);
  return (
    <CandidateDrawer
      {...props}
      candidate={candidate}
      onSaved={(saved) => {
        setCandidate(saved);
        props.onSaved(saved);
      }}
    />
  );
}

const shortlistTag: CandidateTag = { id: "t1", label: "Board ready", colour: "green", retired: false, holders: 1 };

const yasminRecord = {
  personId: "person-1",
  fullName: "Yasmin El-Sayed",
  positions: [],
  tagIds: ["t1"],
  doNotContact: null,
  processingRestriction: null,
} as unknown as PersonRecord;

const liveCall = (overrides: Partial<NotetakerRecording> = {}): NotetakerRecording => ({
  id: "r1",
  meetingId: "m1",
  startsAt: "2026-10-25T10:00:00Z",
  endsAt: "2026-10-25T10:30:00Z",
  title: "Intro call",
  status: "RECORDING",
  failureReason: null,
  hasTranscript: false,
  retryable: false,
  noteId: null,
  suggestionsAsked: false,
  pendingSuggestions: 0,
  appliedSuggestions: 0,
  foundSuggestions: 0,
  suggesting: false,
  liveCopilot: true,
  liveStatus: "LISTENING",
  mayChangeCopilot: false,
  joinAt: null,
  recordingStartedAt: "2026-10-25T10:01:00Z",
  endRequested: false,
  recordingAvailableUntil: null,
  mayDownloadRecording: false,
  ...overrides,
});

const notetakerWith = (...recordings: NotetakerRecording[]) => ({
  offered: true,
  recordings,
  recordableMeetingIds: [],
  callDayMeetingIds: [],
});

/** A tab by its label; a count beside it (Notes 2) is part of its name, so the label is matched as a prefix. */
const activityLine = (
  id: number,
  kind: PersonTimelineEntry["kind"],
  overrides: Partial<PersonTimelineEntry> = {},
): PersonTimelineEntry => ({
  id,
  kind,
  occurredAt: "2026-09-30T10:00:00Z",
  actorUserId: "u1",
  actorName: "Alok Kumar",
  actorAvatarUrl: null,
  personId: "person-1",
  personName: "Yasmin El-Sayed",
  projectId: "p1",
  projectTitle: "Chief Financial Officer",
  details: {},
  noteExcerpt: null,
  noteEditedAt: null,
  noteEditedByName: null,
  changes: [],
  ...overrides,
});

/** The parts of the Profile tab that were tabs of their own, and the folds beside them. */
const PROFILE_FOLDS = ["Summary", "Experience", "Education", "Background", "Compensation"];

/** Opens the currency picker and picks one, as a consultant does. */
const pickCurrency = async (option: string) => {
  await userEvent.click(screen.getByLabelText(/^Currency$/i));
  await userEvent.click(screen.getByRole("option", { name: option }));
};

/** A tab, or a fold of the Profile tab: the tab chosen (where there is a bar) and the fold opened. */
const openTab = async (name: string) => {
  if (!PROFILE_FOLDS.includes(name)) {
    await userEvent.click(screen.getByRole("tab", { name: new RegExp(`^${name}`) }));
    return;
  }
  const profileTab = screen.queryByRole("tab", { name: /^Profile/ });
  if (profileTab) await userEvent.click(profileTab);
  const fold = screen.getByRole("button", { name: new RegExp(`^${name}`), expanded: undefined });
  if (fold.getAttribute("aria-expanded") === "false") await userEvent.click(fold);
};

/** The header's contact details window, where every email and phone is edited and looked up. */
const openContactDetails = async () => {
  const pencil = screen.queryByRole("button", { name: "Edit contact details" });
  await userEvent.click(pencil ?? screen.getAllByRole("button", { name: /^Add (email|phone)$/ })[0]);
  return screen.findByRole("dialog", { name: /Contact details/ });
};

const tabLabels = () =>
  within(screen.getByRole("tablist", { name: "Executive sections" }))
    .getAllByRole("tab")
    .map((tab) => tab.textContent?.replace(/\d+$/, ""));

/**
 * The profile panel and the form behind it. Three things are worth holding onto: a name opens a
 * profile rather than a form, status is the one control that stays live while reading, and a section
 * is saved over the stored profile — the wire is a full replace, so what a section does not show is
 * said again exactly as it was.
 */
describe("CandidateDrawer", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    // The folds are remembered per viewer; one test's folding must not reach the next.
    localStorage.clear();
    vi.mocked(personCrmApi.getPersonPositions).mockResolvedValue([
      {
        candidateId: "c1",
        projectId: "p1",
        positionTitle: "Chief Financial Officer",
        status: "identified",
        addedByUserId: "u1",
        addedByName: "Alok Kumar",
        addedAt: "2026-08-02T09:00:00Z",
        source: "manual",
        workable: true,
      },
    ]);
    vi.mocked(personCrmApi.getPersonNotes).mockResolvedValue([]);
    vi.mocked(poolApi.getPerson).mockResolvedValue(yasminRecord);
    vi.mocked(candidatesApi.getBackground).mockResolvedValue({
      localNational: "not_local_national",
      nationality: "EG",
      gender: "female",
      version: 4,
    });
    vi.mocked(poolApi.tagCatalog).mockResolvedValue([shortlistTag]);
    vi.mocked(personCrmApi.getPositionHistory).mockResolvedValue({ entries: [], truncated: false });
    vi.mocked(notetakerApi.getNotetaker).mockResolvedValue({
      offered: true,
      recordings: [],
      recordableMeetingIds: [],
      callDayMeetingIds: [],
    });
  });

  it("refuses a nameless executive without posting", async () => {
    renderDrawer();

    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    expect(await screen.findByText(/A name is required/i)).toBeInTheDocument();
    expect(candidatesApi.createCandidate).not.toHaveBeenCalled();
  });

  it("asks why before adding someone straight out of process, and sends the reason with the add", async () => {
    const catalog = aCurrentCatalog();
    const notInterested = catalog.stages.flatMap((stage) => stage.statuses).find((status) => status.key === "notInterested")!;
    const catalogRead = vi.spyOn(pipelineApi, "pipelineCatalog").mockResolvedValue(catalog);
    onTestFinished(() => catalogRead.mockRestore());
    vi.mocked(pipelineApi.exitReasons).mockResolvedValue({
      reasons: [{ id: "timing", key: "timing", label: "Timing", requiresNote: false, position: 1, retired: false, statusIds: [notInterested.id] }],
    });
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    renderDrawer();

    await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Haddad");
    await userEvent.click(screen.getByRole("button", { name: /^Status:/ }));
    // A way out is marked as one beside the statuses still in process.
    await userEvent.click(await within(await screen.findByRole("listbox")).findByRole("option", { name: /^Not interested/ }));
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    const dialog = await screen.findByRole("dialog", { name: "Why did Omar Haddad leave?" });
    expect(candidatesApi.createCandidate).not.toHaveBeenCalled();
    await userEvent.selectOptions(within(dialog).getByRole("combobox", { name: "Reason" }), "Timing");
    await userEvent.click(within(dialog).getByRole("button", { name: "Done" }));

    await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
    const payload = vi.mocked(candidatesApi.createCandidate).mock.calls[0][1];
    expect(payload.status).toBe("notInterested");
    expect(payload.exitReasonId).toBe("timing");
  });

  it("takes a name alone — research arrives in pieces", async () => {
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    renderDrawer();

    await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Haddad");
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
    const payload = vi.mocked(candidatesApi.createCandidate).mock.calls[0][1];
    expect(payload.fullName).toBe("Omar Haddad");
    expect(payload.triageCompanyId).toBe("co1");
    // A blank field is an omission, not an empty string the network log would misreport as typed.
    expect(payload.title).toBeUndefined();
  });

  it("records an add's background through its own door after the add, filling only what nobody recorded", async () => {
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    vi.mocked(candidatesApi.getBackground).mockResolvedValue({
      localNational: null,
      nationality: "EG",
      gender: null,
      version: 7,
    });
    vi.mocked(candidatesApi.saveBackground).mockResolvedValue({
      localNational: "not_local_national",
      nationality: "EG",
      gender: "female",
      version: 8,
    });
    renderDrawer();

    expect(screen.getByText("Background stays with your team — client contacts never see it on a profile."))
      .toBeInTheDocument();
    await userEvent.type(screen.getByLabelText(/Full name/i), "Yasmin El-Sayed");
    await userEvent.selectOptions(screen.getByLabelText(/^Local national/i), "Not a local national");
    await userEvent.selectOptions(screen.getByLabelText(/^Nationality/i), "Qatar");
    await userEvent.selectOptions(screen.getByLabelText(/^Gender/i), "Female");
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() => expect(candidatesApi.saveBackground).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.createCandidate).mock.calls[0][1]).not.toHaveProperty("nationality");
    // The person was already known as an Egyptian citizen: the add fills the rest, and leaves that standing.
    expect(candidatesApi.saveBackground).toHaveBeenCalledWith("p1", yasmin.id, {
      localNational: "not_local_national",
      nationality: "EG",
      gender: "female",
      version: 7,
    });
  });

  it("asks nothing of the background door when the add chose no background", async () => {
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    renderDrawer();

    await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Haddad");
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
    expect(candidatesApi.getBackground).not.toHaveBeenCalled();
    expect(candidatesApi.saveBackground).not.toHaveBeenCalled();
  });

  it("splits the language field and drops the blanks a trailing comma leaves", async () => {
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    renderDrawer();

    await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Haddad");
    await userEvent.type(screen.getByLabelText(/Languages/i), "English, Arabic, ");
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.createCandidate).mock.calls[0][1].languages).toEqual([
      "English",
      "Arabic",
    ]);
  });

  it("adds and removes career rows, and posts only the ones filled in", async () => {
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    renderDrawer();

    await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Haddad");
    await userEvent.click(screen.getByRole("button", { name: /Add a post/i }));
    await userEvent.click(screen.getByRole("button", { name: /Add a post/i }));

    await userEvent.type(screen.getByLabelText(/Career 1 company/i), "Almarai");
    await userEvent.type(screen.getByLabelText(/Career 1 title/i), "CFO");
    // The second row is left blank — the empty trailing row every repeatable list grows.
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.createCandidate).mock.calls[0][1].career).toEqual([
      { company: "Almarai", title: "CFO", period: null },
    ]);
  });

  it("refuses a LinkedIn address the server would silently drop", async () => {
    renderDrawer();

    await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Haddad");
    await userEvent.type(screen.getByLabelText(/LinkedIn/i), "javascript:alert(1)");
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    // The server drops it rather than refusing the write, which for a form means a typo posts,
    // toasts success and vanishes. Caught while the field is still on screen instead.
    expect(await screen.findByText(/does not look like a web address/i)).toBeInTheDocument();
    expect(candidatesApi.createCandidate).not.toHaveBeenCalled();
  });

  describe("the LinkedIn lookup", () => {
    const research: LookedUpProfile = {
      linkedinUrl: "https://www.linkedin.com/in/omar-haddad/",
      fullName: "Omar Haddad",
      title: "Group CFO",
      summary: "Finance leader across GCC retail.",
      employerName: "Almarai",
      employerLinkedinUrl: "https://www.linkedin.com/company/almarai/",
      employerLogoUrl: null,
      employerTriageCompanyId: null,
      locationCity: "Riyadh",
      locationCountry: "Saudi Arabia",
      career: [{ company: "Almarai", title: "Group CFO", period: "2021 – Present", location: null }],
      languages: ["English", "Arabic"],
      photoDataUrl: "data:image/jpeg;base64,AAAA",
    };

    it("fills the form from a pasted profile and posts what it filled", async () => {
      vi.mocked(candidatesApi.lookUpProfile).mockResolvedValue({ outcome: "found", profile: research, held: null });
      vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
      renderDrawer({ company: null });

      await userEvent.click(screen.getByLabelText(/LinkedIn profile/i));
      await userEvent.paste("https://www.linkedin.com/in/omar-haddad/");

      expect(await screen.findByText(/Saving adds Almarai to this position's universe/i)).toBeInTheDocument();
      expect(candidatesApi.lookUpProfile).toHaveBeenCalledWith("p1", "https://www.linkedin.com/in/omar-haddad/");
      expect(screen.getByLabelText(/Full name/i)).toHaveValue("Omar Haddad");

      await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));
      await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
      const payload = vi.mocked(candidatesApi.createCandidate).mock.calls[0][1];
      expect(payload).toMatchObject({
        fullName: "Omar Haddad",
        title: "Group CFO",
        employerName: "Almarai",
        linkedinUrl: "https://www.linkedin.com/in/omar-haddad/",
        locationCity: "Riyadh",
        languages: ["English", "Arabic"],
        lookedUpProfile: true,
      });
      expect(payload.career).toEqual([{ company: "Almarai", title: "Group CFO", period: "2021 – Present" }]);
    });

    it("leaves what was already typed, and keeps a company row's employer", async () => {
      vi.mocked(candidatesApi.lookUpProfile).mockResolvedValue({ outcome: "found", profile: research, held: null });
      renderDrawer();

      await userEvent.type(screen.getByLabelText(/Full name/i), "Omar Al-Haddad");
      await userEvent.click(screen.getByLabelText(/LinkedIn profile/i));
      await userEvent.paste("linkedin.com/in/omar-haddad");

      expect(await screen.findByText(/Details filled in below — check them/i)).toBeInTheDocument();
      expect(screen.getByLabelText(/Full name/i)).toHaveValue("Omar Al-Haddad");
      expect(screen.getByLabelText(/^Title$/i)).toHaveValue("Group CFO");
    });

    it("opens the executive this position already maps instead of a second one", async () => {
      const onSaved = vi.fn();
      vi.mocked(candidatesApi.lookUpProfile).mockResolvedValue({
        outcome: "held",
        profile: null,
        held: { candidate: yasmin, addedBy: null, companyLogoUrl: null },
      });
      renderDrawer({ onSaved });

      await userEvent.click(screen.getByLabelText(/LinkedIn profile/i));
      await userEvent.paste("https://www.linkedin.com/in/yasmin/");
      await userEvent.click(await screen.findByRole("button", { name: "Open profile" }));

      expect(onSaved).toHaveBeenCalledWith(yasmin);
      expect(candidatesApi.createCandidate).not.toHaveBeenCalled();
    });

    it("says so when research has no such profile, and the form still takes them by hand", async () => {
      vi.mocked(candidatesApi.lookUpProfile).mockResolvedValue({ outcome: "notFound", profile: null, held: null });
      renderDrawer();

      await userEvent.click(screen.getByLabelText(/LinkedIn profile/i));
      await userEvent.paste("https://www.linkedin.com/in/nobody/");

      expect(await screen.findByText(/couldn't read that profile/i)).toBeInTheDocument();
      expect(screen.getByLabelText(/Full name/i)).toHaveValue("");
    });

    it("takes a first profile's details back out when the next one has none of its own", async () => {
      const sparse: LookedUpProfile = {
        ...research,
        linkedinUrl: "https://www.linkedin.com/in/sparse/",
        fullName: "Sara Sparse",
        summary: null,
        languages: [],
        career: [],
      };
      vi.mocked(candidatesApi.lookUpProfile)
        .mockResolvedValueOnce({ outcome: "found", profile: research, held: null })
        .mockResolvedValueOnce({ outcome: "found", profile: sparse, held: null })
        .mockResolvedValueOnce({ outcome: "notFound", profile: null, held: null });
      renderDrawer({ company: null });

      const field = screen.getByLabelText(/LinkedIn profile/i);
      await userEvent.click(field);
      await userEvent.paste("https://www.linkedin.com/in/omar-haddad/");
      await waitFor(() => expect(screen.getByLabelText(/Languages/i)).toHaveValue("English, Arabic"));

      await userEvent.clear(field);
      await userEvent.paste("https://www.linkedin.com/in/sparse/");
      await waitFor(() => expect(screen.getByLabelText(/Full name/i)).toHaveValue("Sara Sparse"));
      expect(screen.getByLabelText(/Languages/i)).toHaveValue("");

      await userEvent.clear(field);
      await userEvent.paste("https://www.linkedin.com/in/nobody/");
      await waitFor(() => expect(screen.getByLabelText(/Full name/i)).toHaveValue(""));
      expect(screen.getByLabelText(/^Title$/i)).toHaveValue("");
    });

    it("never lets a slower, earlier answer fill the form over the latest one", async () => {
      let answerFirst: (result: ProfileLookupResult) => void = () => {};
      const second: LookedUpProfile = { ...research, linkedinUrl: "https://www.linkedin.com/in/second/", fullName: "Second Person" };
      vi.mocked(candidatesApi.lookUpProfile)
        .mockImplementationOnce(() => new Promise((resolve) => (answerFirst = resolve)))
        .mockResolvedValueOnce({ outcome: "found", profile: second, held: null });
      renderDrawer({ company: null });

      const field = screen.getByLabelText(/LinkedIn profile/i);
      await userEvent.click(field);
      await userEvent.paste("https://www.linkedin.com/in/first/");
      await userEvent.clear(field);
      await userEvent.paste("https://www.linkedin.com/in/second/");
      await waitFor(() => expect(screen.getByLabelText(/Full name/i)).toHaveValue("Second Person"));

      answerFirst({ outcome: "found", profile: research, held: null });
      await new Promise((resolve) => setTimeout(resolve, 0));
      expect(screen.getByLabelText(/Full name/i)).toHaveValue("Second Person");
    });

    it("asks once for an address while its answer is on the way", async () => {
      vi.mocked(candidatesApi.lookUpProfile).mockImplementation(() => new Promise(() => {}));
      renderDrawer();

      const field = screen.getByLabelText(/LinkedIn profile/i);
      await userEvent.click(field);
      await userEvent.paste("https://www.linkedin.com/in/omar-haddad/");
      await userEvent.keyboard("{Enter}{Enter}");

      expect(candidatesApi.lookUpProfile).toHaveBeenCalledTimes(1);
    });

    it("does not claim the research once the address is changed to someone else", async () => {
      vi.mocked(candidatesApi.lookUpProfile).mockResolvedValue({ outcome: "found", profile: research, held: null });
      vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
      renderDrawer();

      const field = screen.getByLabelText(/LinkedIn profile/i);
      await userEvent.click(field);
      await userEvent.paste("https://www.linkedin.com/in/omar-haddad/");
      await screen.findByText(/Details filled in below/i);
      await userEvent.clear(field);
      await userEvent.type(field, "https://example.com/omar");
      await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

      await waitFor(() => expect(candidatesApi.createCandidate).toHaveBeenCalled());
      expect(vi.mocked(candidatesApi.createCandidate).mock.calls[0][1].lookedUpProfile).toBeUndefined();
    });

    it("asks nothing for an address that is not a profile", async () => {
      renderDrawer();

      await userEvent.click(screen.getByLabelText(/LinkedIn profile/i));
      await userEvent.paste("https://www.linkedin.com/company/almarai/");
      await userEvent.tab();

      expect(candidatesApi.lookUpProfile).not.toHaveBeenCalled();
    });
  });

  it("corrects one section over the stored profile, and keeps the panel open", async () => {
    const onSaved = vi.fn();
    const onClose = vi.fn();
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue({
      ...yasmin,
      compensation: { ...yasmin.compensation, baseSalary: 500000 },
    });
    renderDrawer({ candidate: yasmin, company: null, onSaved, onClose }, LiveDrawer);

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));

    // The section's fields, as stored, with the figures in the shape they are read in.
    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("AED UAE Dirham");
    expect(screen.getByLabelText(/^Base$/i)).toHaveValue("420,000");
    // This is not the old whole-record form.
    expect(screen.queryByLabelText(/Full name/i)).not.toBeInTheDocument();
    // Every other pencil waits its turn.
    expect(screen.getByRole("button", { name: /Edit details/i })).toBeDisabled();

    await userEvent.clear(screen.getByLabelText(/^Base$/i));
    await userEvent.type(screen.getByLabelText(/^Base$/i), "500,000");
    // The total follows the typing, so a figure can be checked against what was said on the phone.
    expect(screen.getByTestId("package-total")).toHaveTextContent("AED 500,000");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    const [, candidateId, payload] = vi.mocked(candidatesApi.updateCandidate).mock.calls[0];
    expect(candidateId).toBe("c1");
    expect(payload.compensation?.baseSalary).toBe(500000);
    // The wire is still a full replace, so what the section did not show is said again unchanged.
    expect(payload.fullName).toBe("Yasmin El-Sayed");
    expect(payload.languages).toEqual(["English", "Arabic"]);
    expect(payload.triageCompanyId).toBe("co1");
    // And the columns are left to their own section: omitted, the server leaves every one alone.
    expect(payload.customFields).toBeUndefined();
    // So is the status: replayed from a panel opened before a colleague moved the pill, it moved them back.
    expect(payload).not.toHaveProperty("status");

    // The reader had not finished: the panel shows what the server now holds, and stays.
    expect(onSaved).toHaveBeenCalledWith(expect.objectContaining({ id: "c1" }));
    expect(onClose).not.toHaveBeenCalled();
    // Twice: the Base tile and the total, which for a package with only a base are equal.
    expect(await screen.findAllByText("AED 500,000")).toHaveLength(2);
    expect(screen.queryByLabelText(/^Base$/i)).not.toBeInTheDocument();
  });

  it("clears a figure that was blanked — a replace, not a merge", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    await userEvent.clear(screen.getByLabelText(/^Base$/i));
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].compensation?.baseSalary).toBeNull();
  });

  it("saves a section of a profile research filled past what a save carries, keeping the most recent", async () => {
    const posts = Array.from({ length: 30 }, (_, index) => ({
      company: `Company ${index + 1}`,
      title: "Director",
      period: `${2025 - index}`,
    }));
    const languages = Array.from({ length: 24 }, (_, index) => `Language ${index + 1}`);
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({ candidate: { ...yasmin, career: posts, languages }, company: null });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    const payload = vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2];
    expect(payload.career).toHaveLength(25);
    expect(payload.career?.[0].company).toBe("Company 1");
    expect(payload.languages).toHaveLength(20);
  });

  it("refuses an allowance with pence on the line, rather than saving it cut to a whole amount", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    await userEvent.clear(screen.getByLabelText("Allowance 1 amount"));
    await userEvent.type(screen.getByLabelText("Allowance 1 amount"), "2,500.75");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    expect(await screen.findByText("Allowance must be a whole number")).toBeInTheDocument();
    expect(candidatesApi.updateCandidate).not.toHaveBeenCalled();
  });

  it("shows a career post's own refusal on its row instead of saving nothing in silence", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Experience");
    await userEvent.click(screen.getByRole("button", { name: /Edit experience/i }));
    const period = screen.getByLabelText("Career 1 period");
    await userEvent.clear(period);
    await userEvent.type(period, "x".repeat(61));
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(candidatesApi.updateCandidate).not.toHaveBeenCalled();
  });

  it("offers the currency as a pick, and keeps a stored code the list does not carry", async () => {
    renderDrawer({
      candidate: { ...yasmin, compensation: { ...yasmin.compensation, currency: "INR" } },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));

    // A select whose value matched no option would post blank and clear a fact nobody touched.
    const currency = screen.getByLabelText(/^Currency$/i);
    expect(currency).toHaveTextContent("INR");
    await userEvent.click(currency);
    expect(screen.getByRole("option", { name: "INR" })).toBeInTheDocument();
    expect(screen.getByRole("option", { name: "AED - UAE Dirham" })).toBeInTheDocument();
    expect(screen.getByRole("option", { name: "Not set" })).toBeInTheDocument();
  });

  it("follows the brief's currency until it is overridden, and can go back to it", async () => {
    renderDrawer({
      candidate: { ...yasmin, compensation: { ...yasmin.compensation, currency: null } },
      company: null,
      defaultCurrency: "SAR",
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("SAR Saudi Riyal");
    expect(screen.getByText(/^From brief$/i)).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: /^Override$/i }));
    const currency = screen.getByLabelText(/^Currency$/i);
    expect(currency).toHaveTextContent("SAR");
    await pickCurrency("USD - US Dollar");
    expect(screen.queryByText(/^From brief$/i)).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: /^Reset to brief$/i }));
    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("SAR Saudi Riyal");
  });

  it("opens a package with no currency on file and no brief in AED", async () => {
    renderDrawer({
      candidate: { ...yasmin, compensation: { ...yasmin.compensation, currency: null } },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));

    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("AED UAE Dirham");
    expect(screen.queryByText(/^From brief$/i)).not.toBeInTheDocument();
  });

  it("opens a stored currency other than the brief's as overridden", async () => {
    renderDrawer({ candidate: yasmin, company: null, defaultCurrency: "SAR" });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));

    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("AED UAE Dirham");
    expect(screen.getByRole("button", { name: /^Reset to brief$/i })).toBeInTheDocument();
  });

  it("stores the annual base, the bonus amount, the allowance lines and the LTIP instruments", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({ candidate: yasmin, company: null, defaultCurrency: "AED" });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    const base = screen.getByLabelText(/^Base$/i);
    await userEvent.clear(base);
    await userEvent.type(base, "150,000");
    await userEvent.click(screen.getByRole("radio", { name: "Monthly" }));
    await userEvent.type(screen.getByLabelText(/^Bonus$/i), "45");
    expect(screen.getByText("Calculated: AED 810,000")).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText("Allowance 1 amount"), "414000");
    await userEvent.type(screen.getByLabelText("Allowance 2 amount"), "138000");
    await userEvent.click(screen.getByRole("button", { name: "+ Add" }));
    await userEvent.type(screen.getByLabelText("Allowance 4 name"), "Schooling");
    await userEvent.type(screen.getByLabelText("Allowance 4 amount"), "10000");
    await userEvent.type(screen.getByLabelText(/^LTIP$/i), "1000000");
    await userEvent.click(screen.getByRole("button", { name: "None" }));
    await userEvent.click(screen.getByRole("button", { name: "Options" }));
    await userEvent.click(screen.getByRole("button", { name: "RSUs" }));

    // 1,800,000 + 810,000 + 562,000 + 1,000,000.
    expect(screen.getByTestId("package-total")).toHaveTextContent("AED 4,172,000");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    const sent = vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].compensation;
    expect(sent).toMatchObject({
      currency: "AED",
      baseSalary: 1_800_000,
      bonus: 810_000,
      allowances: 562_000,
      longTermIncentive: 1_000_000,
      // The Education heading was left without a figure, so it is not an allowance of nought.
      allowanceLines: [
        { label: "Housing", amount: 414_000 },
        { label: "Transport", amount: 138_000 },
        { label: "Schooling", amount: 10_000 },
      ],
      // None stands alone: picking an instrument let go of it.
      longTermIncentiveTypes: ["options", "rsus"],
    });
  });

  it("reopens a bonus as its share of base, and a pre-itemised allowance total as one line", async () => {
    renderDrawer({
      candidate: {
        ...yasmin,
        compensation: { ...yasmin.compensation, bonus: 84_000, allowances: 40_000 },
      },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));

    expect(screen.getByLabelText(/^Bonus$/i)).toHaveValue("20%");
    expect(screen.getByLabelText("Allowance 1 name")).toHaveValue("Allowances");
    expect(screen.getByLabelText("Allowance 1 amount")).toHaveValue("40,000");
  });

  it("saves an untouched bonus as it was stored, even where its share of base is not exact", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({
      candidate: { ...yasmin, compensation: { ...yasmin.compensation, bonus: 83_333 } },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    await userEvent.selectOptions(screen.getByLabelText(/^Notice period$/i), "6 months");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].compensation?.bonus).toBe(83_333);
  });

  it("refuses a share of base with no base, rather than dropping the bonus on file", async () => {
    renderDrawer({
      candidate: { ...yasmin, compensation: { ...yasmin.compensation, bonus: 84_000 } },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    await userEvent.clear(screen.getByLabelText(/^Base$/i));
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    expect(await screen.findByText(/A share of base needs a base/i)).toBeInTheDocument();
    expect(candidatesApi.updateCandidate).not.toHaveBeenCalled();
  });

  it("takes a percent sign only in the bonus", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    const base = screen.getByLabelText(/^Base$/i);
    await userEvent.clear(base);
    await userEvent.type(base, "450%");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    expect(await screen.findByText(/Base salary must be a number/i)).toBeInTheDocument();
    expect(candidatesApi.updateCandidate).not.toHaveBeenCalled();
  });

  it("offers the five notice periods, and keeps a stored period the picker does not carry", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({
      candidate: { ...yasmin, compensation: { ...yasmin.compensation, noticePeriod: "6 weeks" } },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    const notice = screen.getByLabelText(/^Notice period$/i);
    expect(notice).toHaveValue("6 weeks");
    expect(within(notice).getByRole("option", { name: "6 weeks (as recorded)" })).toBeInTheDocument();
    // "Not established" is the blank every sibling picker carries; None is a claim, not an absence.
    expect(within(notice).getByRole("option", { name: "Not established" })).toBeInTheDocument();

    await userEvent.selectOptions(notice, "3 months");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].compensation?.noticePeriod)
      .toBe("3 months");
  });

  it("saves what a move would take with the rest of the package, in the package's currency", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    await userEvent.type(screen.getByLabelText(/^Expected base$/i), "1700000");
    await userEvent.type(screen.getByLabelText(/^Expected total package$/i), "4,000,000");
    await userEvent.type(screen.getByLabelText(/^Expectations, in their words$/i), "Wants the LTIP to carry over");
    await userEvent.type(screen.getByLabelText(/^Available from$/i), "Jan 2027");
    await userEvent.selectOptions(screen.getByLabelText(/^Mobility$/i), "Open within the region");
    await userEvent.type(
      screen.getByLabelText(/^Where, or what would make a move work$/i),
      "GCC; family stays in Abu Dhabi",
    );
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].compensation).toMatchObject({
      currency: "AED",
      baseSalary: 420_000,
      noticePeriod: "3 months",
      expectations: {
        expectedBaseSalary: 1_700_000,
        expectedTotalPackage: 4_000_000,
        expectedPackageNote: "Wants the LTIP to carry over",
        availableFrom: "Jan 2027",
        mobility: "region",
        mobilityNote: "GCC; family stays in Abu Dhabi",
      },
    });
  });

  it("saves a mobility set back to Not established as nobody's answer, never as Not open to relocating", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({
      candidate: {
        ...yasmin,
        compensation: {
          ...yasmin.compensation,
          expectations: { ...UNASKED, mobility: "none", availableFrom: "Immediately" },
        },
      },
      company: null,
    });

    await openTab("Compensation");
    await userEvent.click(screen.getByRole("button", { name: /Edit compensation/i }));
    const mobility = screen.getByLabelText(/^Mobility$/i);
    expect(mobility).toHaveValue("none");
    await userEvent.selectOptions(mobility, "Not established");
    await userEvent.clear(screen.getByLabelText(/^Available from$/i));
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    const sent = vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].compensation?.expectations;
    expect(sent?.mobility).toBeNull();
    expect(sent?.availableFrom).toBeNull();
  });

  it("reads a dash under the total for each part of a move nobody has asked about", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Compensation");

    for (const label of ["Expected package", "Available from", "Mobility"]) {
      expect(screen.getByText(label).nextElementSibling).toHaveTextContent(/^—$/);
    }
    expect(screen.getByText("Notice period").nextElementSibling).toHaveTextContent("3 months");
  });

  it("reads what a move would take as one line each, the expected figures in the package's currency", async () => {
    renderDrawer({
      candidate: {
        ...yasmin,
        compensation: {
          ...yasmin.compensation,
          expectations: {
            expectedBaseSalary: 1_700_000,
            expectedTotalPackage: 4_000_000,
            expectedPackageNote: "Wants the LTIP to carry over",
            mobility: "region",
            mobilityNote: "GCC; family stays in Abu Dhabi",
            availableFrom: "Jan 2027",
          },
        },
      },
      company: null,
    });

    await openTab("Compensation");

    expect(
      screen.getByText("AED 4,000,000 total · base 1,700,000 · Wants the LTIP to carry over"),
    ).toBeInTheDocument();
    expect(screen.getByText("Available from").nextElementSibling).toHaveTextContent("Jan 2027");
    expect(screen.getByText("Open within the region · GCC; family stays in Abu Dhabi")).toBeInTheDocument();
  });

  it("offers a new executive the mandate's currency, and never overwrites one already picked", async () => {
    renderDrawer({}, BriefArrivesLate);

    const currency = () => screen.getByLabelText(/^Currency$/i);
    // No brief read yet: the package starts in the default currency, not "Not set".
    expect(currency()).toHaveTextContent("AED");

    await pickCurrency("QAR - Qatari Riyal");
    await userEvent.click(screen.getByRole("button", { name: /brief read/i }));

    // A consultant who already picked one is stating this package is quoted in another.
    expect(currency()).toHaveTextContent("QAR");
    expect(screen.getByRole("button", { name: /^Reset to brief$/i })).toBeInTheDocument();
  });

  it("opens a new executive on the mandate's currency when the brief is already read", async () => {
    renderDrawer({ defaultCurrency: "SAR" });

    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("SAR Saudi Riyal");
    expect(screen.getByText(/^From brief$/i)).toBeInTheDocument();
  });

  it("records background through its own door on the version it opened with, never the profile save", async () => {
    vi.mocked(candidatesApi.getBackground).mockResolvedValue({
      localNational: null,
      nationality: null,
      gender: null,
      version: 4,
    });
    vi.mocked(candidatesApi.saveBackground).mockResolvedValue({
      localNational: "uae_national",
      nationality: "AE",
      gender: "male",
      version: 5,
    });
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({ candidate: yasmin, company: null });

    expect(await screen.findByText("Not confirmed")).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole("button", { name: /Edit background/i })).toBeEnabled());
    await userEvent.click(screen.getByRole("button", { name: /Edit background/i }));
    const local = screen.getByLabelText(/^Local national/i);
    const gender = screen.getByLabelText(/^Gender/i);
    // Not confirmed and Not recorded are the absence of a value, never a fifth status or a fourth gender.
    expect(local).toHaveValue("");
    expect(within(local).getAllByRole("option").map((option) => option.textContent)).toEqual([
      "Not confirmed",
      "UAE national",
      "KSA national",
      "Other GCC national",
      "Not a local national",
    ]);
    expect(gender).toHaveValue("");
    expect(screen.getByText("Counted in the Diversity report. Recorded by your team, never guessed.")).toBeInTheDocument();
    expect(screen.getByText("Citizenship, not where they live.")).toBeInTheDocument();
    expect(screen.getByText("Recorded by your team only. Shown to clients only as report totals.")).toBeInTheDocument();

    await userEvent.selectOptions(local, "UAE national");
    await userEvent.selectOptions(screen.getByLabelText(/^Nationality/i), "United Arab Emirates");
    await userEvent.selectOptions(gender, "Male");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(candidatesApi.saveBackground).toHaveBeenCalledWith("p1", yasmin.id, {
      localNational: "uae_national",
      nationality: "AE",
      gender: "male",
      version: 4,
    });
    const payload = vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2];
    expect(payload).not.toHaveProperty("nationality");
    expect(payload).not.toHaveProperty("gender");
  });

  it("offers nationality as the country catalog by code, and writes no background when none of it changed", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({ candidate: yasmin, company: null });

    expect(await screen.findByText("Egypt")).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole("button", { name: /Edit background/i })).toBeEnabled());
    await userEvent.click(screen.getByRole("button", { name: /Edit background/i }));
    const nationality = screen.getByLabelText(/^Nationality/i);
    expect(nationality).toHaveValue("EG");
    expect(within(nationality).getAllByRole("option")).toHaveLength(9);
    expect(within(nationality).getByRole("option", { name: "Not recorded" })).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(candidatesApi.saveBackground).not.toHaveBeenCalled();
  });

  it("shows the background tiles and the staff note to staff", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    expect(await screen.findByText("Not a local national")).toBeInTheDocument();
    expect(screen.getByText("Background stays with your team — client contacts never see it on a profile."))
      .toBeInTheDocument();
  });

  it("keeps the version a background write moved on to, so a retry after a failed profile save is not stale", async () => {
    vi.mocked(candidatesApi.getBackground).mockResolvedValue({
      localNational: null,
      nationality: null,
      gender: null,
      version: 4,
    });
    vi.mocked(candidatesApi.saveBackground)
      .mockResolvedValueOnce({ localNational: "uae_national", nationality: null, gender: "male", version: 5 })
      .mockResolvedValueOnce({ localNational: "uae_national", nationality: null, gender: "female", version: 6 });
    const failed = new ApiRequestError({ code: "INTERNAL_ERROR", detail: "boom", status: 500, correlationId: "x" });
    vi.mocked(candidatesApi.updateCandidate)
      .mockRejectedValueOnce(failed)
      .mockRejectedValueOnce(failed)
      .mockResolvedValueOnce(yasmin);
    renderDrawer({ candidate: yasmin, company: null });

    await waitFor(() => expect(screen.getByRole("button", { name: /Edit background/i })).toBeEnabled());
    await userEvent.click(screen.getByRole("button", { name: /Edit background/i }));
    await userEvent.selectOptions(screen.getByLabelText(/^Local national/i), "UAE national");
    await userEvent.selectOptions(screen.getByLabelText(/^Gender/i), "Male");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));
    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalledTimes(1));

    // The background is already saved, so a retry of the same values writes it no second time...
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));
    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalledTimes(2));
    expect(candidatesApi.saveBackground).toHaveBeenCalledTimes(1);

    // ...and a change made in the form still open is sent on the version that write moved on to.
    await userEvent.selectOptions(screen.getByLabelText(/^Gender/i), "Female");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));
    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalledTimes(3));
    expect(vi.mocked(candidatesApi.saveBackground).mock.calls[1][2]).toEqual({
      localNational: "uae_national",
      nationality: null,
      gender: "female",
      version: 5,
    });
    expect(await screen.findByText("Background saved")).toBeInTheDocument();
  });

  it("says the background could not be read, rather than showing it as unrecorded, and reads it again on Try again", async () => {
    vi.mocked(candidatesApi.getBackground).mockRejectedValue(
      new ApiRequestError({ code: "INTERNAL_ERROR", detail: "boom", status: 500, correlationId: "x" }),
    );
    renderDrawer({ candidate: yasmin, company: null });

    const failure = await screen.findByText(/Couldn't load the background\./);
    expect(screen.queryByText("Not confirmed")).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Edit background/i })).toBeDisabled();

    vi.mocked(candidatesApi.getBackground).mockResolvedValue({
      localNational: "not_local_national",
      nationality: "EG",
      gender: "female",
      version: 4,
    });
    // The fold opens on Edit; a reader who only wants to retry opens it by hand.
    await userEvent.click(screen.getByRole("button", { name: /^Background/ }));
    await userEvent.click(within(failure.closest("[role=alert]") as HTMLElement).getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("Not a local national")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Edit background/i })).toBeEnabled();
  });

  it("writes a note about this position by default, and lists it with its author", async () => {
    const written: PersonNote = {
      id: "n1",
      kind: "general",
      body: "Call in May",
      format: "plain",
      pinned: false,
      projectId: "p1",
      projectTitle: "Chief Financial Officer",
      authorUserId: "u1",
      authorName: "Alok Kumar",
      authorAvatarUrl: null,
      createdAt: new Date().toISOString(),
      editedAt: null,
      editedByName: null,
      editable: true,
    };
    vi.mocked(personCrmApi.writePersonNote).mockResolvedValue(written);
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Notes");
    expect(await screen.findByText(/No notes yet/i)).toBeInTheDocument();
    await waitFor(() =>
      expect(screen.getByRole("radio", { name: "This position" })).toHaveAttribute("title", "Chief Financial Officer"),
    );
    expect(screen.getByRole("radio", { name: "This position" })).toBeChecked();
    vi.mocked(personCrmApi.getPersonNotes).mockResolvedValue([written]);
    expect(screen.queryByRole("radiogroup", { name: "Kind of note" })).not.toBeInTheDocument();
    await typeInto(await screen.findByRole("textbox", { name: "New note" }), "Call in May");
    await userEvent.click(screen.getByRole("button", { name: /Save note/i }));

    await waitFor(() =>
      expect(personCrmApi.writePersonNote).toHaveBeenCalledWith("p1", "c1", {
        kind: "general",
        body: "Call in May",
        format: "markdown",
      }),
    );
    // A note is never a field of the profile: the row's replace is not touched.
    expect(candidatesApi.updateCandidate).not.toHaveBeenCalled();
    expect(await screen.findByText("Call in May")).toBeInTheDocument();
    expect(screen.getByText("Alok Kumar", { selector: "span" })).toBeInTheDocument();
    // Read from inside the position, a note never repeats which position it is about.
    expect(screen.queryByText("About Chief Financial Officer")).not.toBeInTheDocument();
  });

  it("draws this position's activity as cards with who and when, and opens one read-only", async () => {
    vi.mocked(personCrmApi.getPositionHistory).mockResolvedValue({
      entries: [
        activityLine(12, "STATUS_CHANGED", {
          details: { from: "contacted", to: "engaged", fromLabel: "Contacted", toLabel: "Engaged" },
        }),
        activityLine(11, "ADDED_TO_POOL", { details: { door: "EXTENSION" }, occurredAt: "2026-09-08T10:00:00Z" }),
      ],
      truncated: false,
    });
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Activity");
    const status = await screen.findByRole("button", { name: /^Alok Kumar moved the status/ });
    expect(within(status).getByText("Engaged")).toBeInTheDocument();
    expect(within(status).getByText("Contacted")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /^Alok Kumar added them to Chief Financial Officer/ })).toHaveTextContent(
      "Captured with the plugin",
    );
    expect(screen.getByText("Start of this position's history")).toBeInTheDocument();

    await userEvent.click(status);
    const dialog = await screen.findByRole("dialog", { name: "Status changed to Engaged" });
    expect(within(dialog).getByText("Moved by hand")).toBeInTheDocument();
    expect(within(dialog).getByText(/Read-only/)).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog", { name: "Status changed to Engaged" })).not.toBeInTheDocument();
  });

  it("opens a note card's whole note, and Open in Notes takes the drawer to it", async () => {
    Element.prototype.scrollIntoView = vi.fn();
    vi.mocked(personCrmApi.getPersonNotes).mockResolvedValue([
      {
        id: "note-1",
        kind: "call",
        body: "Open to a group CFO move; wants Dubai. Notice is three months.",
        format: "plain",
        pinned: true,
        projectId: "p1",
        projectTitle: "Chief Financial Officer",
        authorUserId: "u1",
        authorName: "Alok Kumar",
        authorAvatarUrl: null,
        createdAt: "2026-09-30T10:00:00Z",
        editedAt: null,
        editedByName: null,
        editable: true,
      },
    ]);
    vi.mocked(personCrmApi.getPositionHistory).mockResolvedValue({
      entries: [
        activityLine(20, "NOTE_ADDED", {
          details: { noteId: "note-1", kind: "CALL" },
          noteExcerpt: "Open to a group CFO move; wants Dubai.",
        }),
      ],
      truncated: false,
    });
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Activity");
    await userEvent.click(await screen.findByRole("button", { name: /^Alok Kumar logged a call/ }));
    const dialog = await screen.findByRole("dialog", { name: "Call note" });
    expect(await within(dialog).findByText(/Notice is three months/)).toBeInTheDocument();
    expect(within(dialog).getByText("Pinned")).toBeInTheDocument();

    // A call is Outreach's, not a plain note: the drawer takes the reader to its timeline.
    await userEvent.click(within(dialog).getByRole("button", { name: /Open in Outreach/ }));
    expect(screen.queryByRole("dialog", { name: "Call note" })).not.toBeInTheDocument();
    expect(await screen.findByRole("tab", { name: "Outreach", selected: true })).toBeInTheDocument();
  });

  it("says why the activity could not be read, and reads it again on Try again", async () => {
    vi.mocked(personCrmApi.getPositionHistory)
      .mockRejectedValueOnce(new ApiRequestError({ code: "INTERNAL_ERROR", detail: "boom", status: 500, correlationId: "x" }))
      .mockResolvedValueOnce({ entries: [activityLine(5, "PROFILE_EDITED")], truncated: false });
    renderDrawer({ candidate: yasmin, company: null });

    await openTab("Activity");
    const failure = await screen.findByRole("alert");
    expect(failure).toHaveTextContent("Couldn't load the activity.");
    await userEvent.click(within(failure).getByRole("button", { name: "Try again" }));
    expect(await screen.findByRole("button", { name: /^Alok Kumar edited the profile/ })).toBeInTheDocument();
  });

  it("moves on to the profile it added rather than back to the grid", async () => {
    const onSaved = vi.fn();
    const onClose = vi.fn();
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue(yasmin);
    renderDrawer({ onSaved, onClose });

    await userEvent.type(screen.getByLabelText(/Full name/i), "Yasmin El-Sayed");
    await userEvent.click(screen.getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() => expect(onSaved).toHaveBeenCalledWith(yasmin));
    expect(onClose).not.toHaveBeenCalled();
  });

  it("opens an existing executive as a profile, not as a form", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    // A consultant clicking a name is reading. A form that opens on every click is one you dismiss
    // without looking at.
    expect(screen.getByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    expect(screen.getByText("Regional Foods Co.")).toBeInTheDocument();
    expect(screen.getByText("English")).toBeInTheDocument();
    expect(screen.getByText("Arabic")).toBeInTheDocument();
    expect(screen.queryByLabelText(/Full name/i)).not.toBeInTheDocument();

    await openTab("Compensation");
    expect(screen.getByText("3 months")).toBeInTheDocument();
    // Twice: the Base tile and the section's total, which for a package with only a base are equal.
    expect(screen.getAllByText(/AED 420,000/)).toHaveLength(2);
  });

  it("reads back the allowance lines and LTIP instruments the editor saved", async () => {
    renderDrawer({
      candidate: {
        ...yasmin,
        compensation: {
          ...yasmin.compensation,
          allowances: 552_000,
          longTermIncentive: 1_000_000,
          allowanceLines: [
            { label: "Housing", amount: 414_000 },
            { label: "Transport", amount: 138_000 },
            { label: null, amount: null },
          ],
          longTermIncentiveTypes: ["options", "rsus"],
        },
      },
      company: null,
    });

    await openTab("Compensation");
    const breakdown = screen.getByText("Allowance breakdown").nextElementSibling as HTMLElement;
    // The empty row the editor left is not read back as an allowance.
    expect(within(breakdown).getAllByRole("listitem")).toHaveLength(2);
    expect(screen.getByText("Housing")).toBeInTheDocument();
    expect(screen.getByText("AED 414,000")).toBeInTheDocument();
    expect(screen.getByText("Transport")).toBeInTheDocument();
    expect(screen.getByText("AED 138,000")).toBeInTheDocument();
    expect(screen.getByText("AED 1,000,000 · Options, RSUs")).toBeInTheDocument();
  });

  it("reads a career as a timeline: one employer for consecutive posts, the open one flagged", async () => {
    renderDrawer({
      candidate: {
        ...yasmin,
        career: [
          { company: "Almarai", title: "CFO", period: "Jan 2021 – Present" },
          { company: "Almarai", title: "Finance Director", period: "2017 – 2021" },
          { company: "Regional Foods Co.", title: "Controller", period: "2012 – 2017" },
        ],
      },
      company: null,
    });

    // Two posts, one employer heading — the way a profile shows a promotion.
    expect(screen.getAllByText("Almarai")).toHaveLength(1);
    expect(screen.getByText("CFO")).toBeInTheDocument();
    expect(screen.getByText("Finance Director")).toBeInTheDocument();
    expect(screen.getByText("Current")).toBeInTheDocument();
    // The raw period is what the source said; the tenure is worked out beside it, never instead.
    expect(screen.getByText("2017 – 2021")).toBeInTheDocument();
    expect(screen.getByText("· 4 yrs")).toBeInTheDocument();
  });

  it("shows four posts of a long history and offers the rest", async () => {
    const career = Array.from({ length: 6 }, (_, index) => ({
      company: `Employer ${index + 1}`,
      title: `Post ${index + 1}`,
      period: null,
    }));
    renderDrawer({ candidate: { ...yasmin, career }, company: null });
    await openTab("Experience");

    expect(screen.getByText("Post 4")).toBeInTheDocument();
    expect(screen.queryByText("Post 5")).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: /Show all 6 posts/i }));

    expect(screen.getByText("Post 6")).toBeInTheDocument();
  });

  it("folds a section on its header, and keeps that fold for the next profile", async () => {
    const { unmount } = renderDrawer({ candidate: summarised, company: null });

    const background = screen.getByRole("button", { name: /^Background/ });
    expect(background).toHaveAttribute("aria-expanded", "false");
    await userEvent.click(background);
    expect(background).toHaveAttribute("aria-expanded", "true");
    await userEvent.click(screen.getByRole("button", { name: /^Summary/ }));

    // A fold is the reader's preference, not a fact about one candidate.
    unmount();
    renderDrawer({ candidate: { ...summarised, id: "c2", fullName: "Omar Haddad" }, company: null });
    expect(screen.getByRole("button", { name: /^Background/ })).toHaveAttribute("aria-expanded", "true");
    // Except Summary, which every profile opens on; everything else waits to be asked for.
    expect(screen.getByRole("button", { name: /^Summary/ })).toHaveAttribute("aria-expanded", "true");
    expect(screen.getByRole("button", { name: /^Experience/ })).toHaveAttribute("aria-expanded", "false");
    expect(screen.getByRole("button", { name: /^Compensation/ })).toHaveAttribute("aria-expanded", "false");
  });

  it("shows education and skills only when research produced them", async () => {
    const { unmount } = renderDrawer({ candidate: yasmin, company: null });
    // Nothing edits them, so an empty section would nag about something nobody here can supply.
    expect(screen.queryByRole("button", { name: /^Education/ })).not.toBeInTheDocument();
    expect(screen.queryByText(/^Skills$/)).not.toBeInTheDocument();
    unmount();

    renderDrawer({
      candidate: {
        ...yasmin,
        education: [{ school: "AUC", degree: "MBA, Finance", period: "2010 – 2012" }],
        skills: ["Financial Planning"],
      },
      company: null,
    });

    expect(screen.getByRole("button", { name: /^Education/ })).toBeInTheDocument();
    expect(screen.getByText("MBA, Finance")).toBeInTheDocument();
    expect(screen.getByText("Financial Planning")).toBeInTheDocument();
  });

  it("shows the mandate's own columns on the profile, read-only", async () => {
    const { unmount } = renderDrawer({ candidate: yasmin, company: null });
    expect(screen.queryByRole("button", { name: /Your columns/ })).not.toBeInTheDocument();
    unmount();

    renderDrawer({
      candidate: { ...yasmin, customFields: { board_seats: "3", chartered: "true" } },
      company: null,
      customColumns: [
        {
          id: "col1",
          target: "candidate",
          fieldKey: "board_seats",
          label: "Board seats",
          dataType: "number",
          displayOrder: 0,
          hidden: false,
        },
        {
          id: "col2",
          target: "candidate",
          fieldKey: "chartered",
          label: "Chartered",
          dataType: "boolean",
          displayOrder: 1,
          hidden: false,
        },
      ],
    });

    expect(screen.getByText("Board seats")).toBeInTheDocument();
    expect(screen.getByText("3")).toBeInTheDocument();
    expect(screen.getByText("Yes")).toBeInTheDocument();
    // Values are edited through Edit like every other field, never in the profile. The one box open
    // here is the note composer, which writes a note and no field.
    expect(
      screen.queryAllByRole("textbox").filter((box) => box.getAttribute("aria-label") !== "New note"),
    ).toHaveLength(0);
  });

  it("will not render a stored profile URL a browser should not follow", async () => {
    // The write-side gate is covered by `aHostileProfileUrlIsDropped` on the server. This is the other
    // half: a value stored before that gate existed — or posted by the plugin — must not reach an href
    // just because the render side trusted the writer.
    renderDrawer({
      candidate: { ...yasmin, linkedinUrl: "javascript:alert(1)" },
      company: null,
    });

    // Folded sections are hidden from the accessibility tree; `hidden` looks inside them too. The profile address is
    // the header's, written to in Uncava's own composer, so the only links drawn are the contacts' own mail links.
    expect(
      screen
        .queryAllByRole("link", { hidden: true })
        .map((link) => link.getAttribute("href"))
        .filter((href) => !href?.startsWith("mailto:")),
    ).toEqual([]);
    expect(screen.queryByText("javascript:alert(1)")).not.toBeInTheDocument();
  });

  it("renders a real profile URL as a link beside the name, and nowhere under Contact", async () => {
    renderDrawer({
      candidate: { ...yasmin, linkedinUrl: "https://linkedin.com/in/yasmin" },
      company: null,
    });

    expect(screen.getByRole("link", { name: /LinkedIn profile/i })).toHaveAttribute(
      "href",
      "https://linkedin.com/in/yasmin",
    );

    const contactDetails = await openContactDetails();
    expect(within(contactDetails).queryByRole("link", { name: /linkedin.com\/in\/yasmin/i })).not.toBeInTheDocument();
  });

  it("keeps the header to the name, its link, the status and the details pencil", async () => {
    renderDrawer({
      candidate: { ...yasmin, source: "extension", aiInferredFields: ["seniority"] },
      company: null,
    });

    expect(screen.getByRole("button", { name: /^Status: / })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Edit details/i })).toBeInTheDocument();
    expect(screen.queryByText("Plugin")).not.toBeInTheDocument();
    // The level is read where the rest of the background is, still flagged while it is the AI's.
    const level = screen.getByText("N-1").parentElement as HTMLElement;
    expect(level).toHaveTextContent("Seniority");
    expect(within(level).getByRole("img", { name: "AI-suggested", hidden: true })).toBeInTheDocument();
  });

  it("edits the profile link with the details, through the profile write", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue({ ...yasmin, linkedinUrl: "https://linkedin.com/in/new" });
    renderDrawer({ candidate: { ...yasmin, linkedinUrl: "https://linkedin.com/in/yasmin" }, company: null });

    await userEvent.click(screen.getByRole("button", { name: /Edit details/i }));
    const link = screen.getByRole("textbox", { name: "LinkedIn" });
    await userEvent.clear(link);
    await userEvent.type(link, "linkedin.com/in/new");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    const [, , payload] = vi.mocked(candidatesApi.updateCandidate).mock.calls[0];
    // As typed: the server promotes a bare host, as it does for every other section.
    expect(payload.linkedinUrl).toBe("linkedin.com/in/new");
    expect(payload.fullName).toBe("Yasmin El-Sayed");
  });

  it("puts another person's hold on the profile onto the LinkedIn field", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockRejectedValue(
      new ApiRequestError({ code: "PERSON_PROFILE_HELD", detail: "held", status: 409, correlationId: "x" }),
    );
    renderDrawer({ candidate: yasmin, company: null });

    await userEvent.click(screen.getByRole("button", { name: /Edit details/i }));
    const link = screen.getByRole("textbox", { name: "LinkedIn" });
    await userEvent.type(link, "linkedin.com/in/someone-else");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    expect(await screen.findByText(/already has that LinkedIn profile/)).toBeInTheDocument();
    expect(link).toHaveAttribute("aria-invalid", "true");
  });

  it("lets the profile link of a person the plugin captured be corrected, since people move their address", async () => {
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderDrawer({
      candidate: { ...yasmin, linkedinUrl: "https://linkedin.com/in/yasmin", linkedinUrlLocked: true },
      company: null,
    });

    await userEvent.click(screen.getByRole("button", { name: /Edit details/i }));
    const link = screen.getByRole("textbox", { name: "LinkedIn" });
    await userEvent.clear(link);
    await userEvent.type(link, "linkedin.com/in/yasmin-new");
    await userEvent.click(screen.getByRole("button", { name: /^Save$/i }));

    await waitFor(() => expect(candidatesApi.updateCandidate).toHaveBeenCalled());
    expect(vi.mocked(candidatesApi.updateCandidate).mock.calls[0][2].linkedinUrl).toContain("linkedin.com/in/yasmin-new");
  });

  it("keeps status live while reading, without replacing the profile", async () => {
    vi.mocked(candidatesApi.changeCandidateStatus).mockResolvedValue({
      ...yasmin,
      status: "contacted",
    });
    renderDrawer({ candidate: yasmin, company: null });

    await pickStatus(/^Status:/, "Contacted");

    await waitFor(() =>
      expect(candidatesApi.changeCandidateStatus).toHaveBeenCalledWith("p1", "c1", "contacted", null),
    );
    // The point of the separate write: a pill flicked while reading must not re-submit a profile that
    // has been on screen for a while.
    expect(candidatesApi.updateCandidate).not.toHaveBeenCalled();
  });

  it("offers an Undo that puts the status back to the one it left", async () => {
    vi.mocked(candidatesApi.changeCandidateStatus)
      .mockResolvedValueOnce({ ...yasmin, status: "contacted" })
      .mockResolvedValueOnce(yasmin);
    renderDrawer({ candidate: yasmin, company: null });

    await pickStatus(/^Status:/, "Contacted");
    await userEvent.click(await screen.findByRole("button", { name: "Undo" }));

    await waitFor(() =>
      expect(candidatesApi.changeCandidateStatus).toHaveBeenLastCalledWith("p1", "c1", "interested", null),
    );
    expect(await screen.findByText("Yasmin El-Sayed is now interested")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Undo" })).not.toBeInTheDocument();
  });

  it("gives a reader who cannot write the profile and neither control", async () => {
    renderDrawer({ candidate: yasmin, company: null, canWrite: false });

    expect(screen.getByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /^Edit / })).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/^Status$/i)).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/New note/i)).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Remove from mandate/i })).not.toBeInTheDocument();
    // Notes, history and other positions are staff-only: a client seat's drawer never asks.
    expect(screen.queryByText("Notes")).not.toBeInTheDocument();
    expect(screen.queryByText("History")).not.toBeInTheDocument();
    expect(personCrmApi.getPersonNotes).not.toHaveBeenCalled();
    expect(personCrmApi.getPositionHistory).not.toHaveBeenCalled();
  });

  it("cancels a section on Escape and leaves the panel open", async () => {
    const onClose = vi.fn();
    renderDrawer({ candidate: summarised, company: null, onClose });

    await userEvent.click(screen.getByRole("button", { name: /Edit summary/i }));
    expect(screen.getByLabelText(/Profile summary/i)).toBeInTheDocument();
    await userEvent.keyboard("{Escape}");

    // Escape means "not this section", not "not this person": the reader had not finished.
    expect(screen.queryByLabelText(/Profile summary/i)).not.toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    expect(onClose).not.toHaveBeenCalled();

    // Cancel does the same.
    await userEvent.click(screen.getByRole("button", { name: /Edit summary/i }));
    await userEvent.click(screen.getByRole("button", { name: /^Cancel$/i }));
    expect(screen.queryByLabelText(/Profile summary/i)).not.toBeInTheDocument();
    expect(onClose).not.toHaveBeenCalled();
  });

  it("splits the profile into the mockup's tabs, and opens the next person on the tab this one was left on", async () => {
    const { unmount } = renderDrawer({ candidate: summarised, company: null });

    expect(tabLabels()).toEqual(["Profile", "Notes", "Documents", "Assessment", "Outreach", "Activity"]);
    expect(screen.getByRole("tab", { name: "Profile" })).toHaveAttribute("aria-selected", "true");
    expect(screen.getByRole("button", { name: /^Summary/ })).toHaveAttribute("aria-expanded", "true");
    expect(screen.getByRole("button", { name: /^Experience/ })).toHaveAttribute("aria-expanded", "false");

    await openTab("Activity");
    expect(screen.queryByRole("button", { name: /^Summary/ })).not.toBeInTheDocument();

    unmount();
    renderDrawer({ candidate: { ...yasmin, id: "c2", fullName: "Omar Haddad" }, company: null });
    expect(screen.getByRole("tab", { name: "Activity" })).toHaveAttribute("aria-selected", "true");
  });

  it("puts a Copilot tab first only while a call's live copilot runs, and never opens it unasked", async () => {
    vi.mocked(notetakerApi.getNotetaker).mockResolvedValue(notetakerWith(liveCall()));
    renderDrawer({ candidate: yasmin, company: null });

    await waitFor(() => expect(tabLabels()[0]).toBe("Copilot"));
    expect(screen.getByRole("tab", { name: "Profile" })).toHaveAttribute("aria-selected", "true");
    await openTab("Copilot");
    expect(screen.getByText("Copilot of r1")).toBeInTheDocument();
  });

  it("offers no Copilot tab for a call recorded without one, or one stopped", async () => {
    vi.mocked(notetakerApi.getNotetaker).mockResolvedValue(
      notetakerWith(liveCall({ liveCopilot: false, liveStatus: null }), liveCall({ id: "r2", liveStatus: "STOPPED" })),
    );
    renderDrawer({ candidate: yasmin, company: null });

    await waitFor(() => expect(notetakerApi.getNotetaker).toHaveBeenCalled());
    await screen.findByRole("tab", { name: "Profile" });
    expect(tabLabels()).not.toContain("Copilot");
  });

  it("keeps the Copilot tab while it is open after the copilot stops, and lets it go once left", async () => {
    vi.mocked(notetakerApi.getNotetaker).mockResolvedValue(notetakerWith(liveCall()));
    renderDrawer({ candidate: yasmin, company: null });
    await waitFor(() => expect(tabLabels()[0]).toBe("Copilot"));
    await openTab("Copilot");

    vi.mocked(notetakerApi.getNotetaker).mockResolvedValue(notetakerWith(liveCall({ status: "PROCESSING" })));
    await userEvent.click(screen.getByRole("button", { name: "read the Notetaker again" }));
    await waitFor(() => expect(notetakerApi.getNotetaker).toHaveBeenCalledTimes(2));
    expect(screen.getByRole("tab", { name: "Copilot" })).toHaveAttribute("aria-selected", "true");
    expect(screen.getByText("Copilot of r1")).toBeInTheDocument();

    await openTab("Notes");
    expect(tabLabels()).not.toContain("Copilot");
  });

  it("keeps the AI assessment off the profile: it is the Assessment tab's", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    const folds = screen
      .getAllByRole("button", { name: /^(Summary|Experience|Compensation|Background|AI assessment)/ })
      .map((fold) => fold.textContent?.match(/^(Summary|Experience|Compensation|Background|AI assessment)/)?.[0]);
    expect(folds).toEqual(["Summary", "Experience", "Background", "Compensation"]);
    expect(screen.queryByRole("button", { name: "AI deep enrich" })).not.toBeInTheDocument();
  });

  it("brings a linked note forward though the drawer is already open on someone else's career tab", async () => {
    const scrollIntoView = vi.fn();
    Element.prototype.scrollIntoView = scrollIntoView;
    vi.mocked(personCrmApi.getPersonNotes).mockResolvedValue([
      {
        id: "n1",
        kind: "call",
        body: "Open to a move in Q1.",
        format: "plain",
        pinned: false,
        projectId: "p1",
        projectTitle: "Chief Financial Officer",
        authorUserId: "u1",
        authorName: "Alok Kumar",
        authorAvatarUrl: null,
        createdAt: "2026-10-03T08:00:00Z",
        editedAt: null,
        editedByName: null,
        editable: true,
      },
    ]);
    renderDrawer({ candidate: yasmin, company: null }, NoteLinkArrives);
    expect(await screen.findByRole("tab", { name: "Profile", selected: true })).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "follow the link" }));

    // A call note is Outreach's: the link lands on its timeline.
    expect(await screen.findByRole("tab", { name: "Outreach", selected: true })).toBeInTheDocument();
  });

  it("opens on the Outreach tab for a bell row's reply or booked call", async () => {
    renderDrawer({ candidate: yasmin, company: null, focusSection: "meetings" });

    expect(await screen.findByRole("tab", { name: "Outreach", selected: true })).toBeInTheDocument();
  });

  it("draws Outreach as the conversation: log a call or a LinkedIn message, the timeline, and the contacts last", async () => {
    renderDrawer({ candidate: yasmin, company: null, focusSection: "outreach" });

    const panel = await screen.findByRole("tabpanel", { name: "Outreach" });
    expect(within(panel).getByRole("button", { name: "Log call" })).toBeInTheDocument();
    expect(within(panel).getByRole("button", { name: "Log LinkedIn" })).toBeInTheDocument();
    expect(within(panel).getByRole("button", { name: "Log meeting" })).toBeInTheDocument();
    expect(within(panel).getByRole("region", { name: "History" })).toBeInTheDocument();
    const contact = within(panel).getByRole("region", { name: "Contact" });
    expect(within(contact).getByText("yasmin@example.com")).toBeInTheDocument();

    await userEvent.click(within(panel).getByRole("button", { name: "Log LinkedIn" }));
    const dialog = await screen.findByRole("dialog", { name: /Log a LinkedIn message with/ });
    // The button chose the kind: the dialog offers no switch to another.
    expect(within(dialog).queryByRole("radiogroup", { name: "What you are logging" })).not.toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole("button", { name: "Close" }));

    await userEvent.click(within(contact).getByRole("button", { name: "Edit contact details" }));
    expect(await screen.findByRole("dialog", { name: /Contact details/ })).toBeInTheDocument();
  });

  it("says who last called under Phone, even for someone with no phone on record", async () => {
    vi.mocked(conversationApi.getConversation).mockResolvedValue({
      keyDates: {
        addedAt: null,
        firstContactedAt: null,
        repliedAt: null,
        lastActivityAt: null,
        lastCall: { at: "2026-09-14T08:30:00Z", outcome: "wrong_number", byUserId: "u2", byName: "Sara Al-Mansour" },
      },
      composer: { recentApproach: null },
      events: [],
      truncated: false,
    } as unknown as conversationApi.Conversation);
    renderDrawer({ candidate: yasmin, company: null, focusSection: "outreach" });

    const panel = await screen.findByRole("tabpanel", { name: "Outreach" });
    const contact = within(panel).getByRole("region", { name: "Contact" });
    expect(await within(contact).findByText(/^Last call .* · Wrong number · Sara Al-Mansour$/)).toBeInTheDocument();
    expect(within(contact).queryByRole("link", { name: /^Call / })).not.toBeInTheDocument();
  });

  it("opens the contact details window for a bounce, on the tab the viewer reads", async () => {
    renderDrawer({ candidate: yasmin, company: null, focusSection: "contact" });

    expect(await screen.findByRole("dialog", { name: /Contact details/ })).toBeInTheDocument();
    expect(screen.getByRole("tab", { name: "Profile" })).toHaveAttribute("aria-selected", "true");
  });

  it("keeps tags in the header, notes and documents on their own tabs, and no Positions tab", async () => {
    renderDrawer({ candidate: yasmin, company: null });

    // Tags are a fact about the person, on view whichever tab is open.
    expect(await screen.findByRole("button", { name: "Remove tag Board ready" })).toBeInTheDocument();
    await openTab("Notes");
    expect(screen.getByRole("tabpanel", { name: /^Notes/ })).toContainElement(screen.getByRole("region", { name: "Notes" }));
    await openTab("Documents");
    expect(screen.getByRole("tabpanel", { name: /^Documents/ })).toContainElement(
      screen.getByRole("button", { name: "Upload" }),
    );
    // The person's other positions are the Candidates page's drawer's alone: this one's bar was too crowded.
    expect(screen.queryByRole("tab", { name: /^Positions/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "Other positions" })).not.toBeInTheDocument();
  });

  it("docks the next action in a footer every tab shares, and keeps the rest behind More actions", async () => {
    const onClose = vi.fn();
    const onRemove = vi.fn();
    renderDrawer({ candidate: yasmin, company: null, onClose, onDelete: onRemove });

    await openTab("Activity");
    const footer = screen.getByRole("contentinfo");
    expect(await within(footer).findByText("No next action for Yasmin")).toBeInTheDocument();
    expect(within(footer).queryByRole("button", { name: "Remove from mandate" })).toBeNull();

    await userEvent.click(within(footer).getByRole("button", { name: "More actions" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Remove from mandate" }));
    expect(onRemove).toHaveBeenCalledWith(expect.objectContaining({ id: "c1" }));

    await userEvent.click(within(footer).getByRole("button", { name: "More actions" }));
    await userEvent.click(screen.getByRole("menuitem", { name: "Add note" }));
    expect(screen.getByRole("tab", { name: /^Notes/ })).toHaveAttribute("aria-selected", "true");

    await userEvent.click(screen.getByRole("button", { name: "Close" }));
    expect(onClose).toHaveBeenCalled();
  });

  it("adds the person to another position from behind More actions, once their record is read", async () => {
    renderDrawer({ candidate: yasmin, company: null });
    await waitFor(() => expect(poolApi.getPerson).toHaveBeenCalledWith("person-1", expect.anything()));

    const footer = screen.getByRole("contentinfo");
    await userEvent.click(within(footer).getByRole("button", { name: "More actions" }));
    await userEvent.click(await screen.findByRole("menuitem", { name: "Add to position" }));

    expect(await screen.findByRole("dialog", { name: "Add Yasmin El-Sayed to a position" })).toBeInTheDocument();
  });

  it("offers no other position where the person's record cannot be read", async () => {
    vi.mocked(poolApi.getPerson).mockRejectedValue(
      new ApiRequestError({ code: "FORBIDDEN", detail: "Forbidden", status: 403, correlationId: "x" }),
    );
    renderDrawer({ candidate: yasmin, company: null });
    await waitFor(() => expect(poolApi.getPerson).toHaveBeenCalled());

    await userEvent.click(within(screen.getByRole("contentinfo")).getByRole("button", { name: "More actions" }));

    expect(await screen.findByRole("menuitem", { name: "Add note" })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Add to position" })).toBeNull();
  });

  it("offers what the profile lacks as one line of additions instead of empty sections", async () => {
    renderDrawer({ candidate: { ...yasmin, career: [], languages: [] }, company: null });

    const additions = screen.getByRole("group", { name: "Add to the profile" });
    expect(within(additions).getAllByRole("button").map((chip) => chip.textContent)).toEqual([
      "Summary",
      "Experience",
      "Languages",
    ]);
    expect(screen.queryByRole("button", { name: /Edit summary/i })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Edit experience/i })).not.toBeInTheDocument();
    expect(screen.queryByText("No languages recorded.")).not.toBeInTheDocument();

    await userEvent.click(within(additions).getByRole("button", { name: "Summary" }));
    expect(screen.getByLabelText(/Profile summary/i)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /^Cancel$/i }));
    expect(screen.queryByLabelText(/Profile summary/i)).not.toBeInTheDocument();
    expect(within(additions).getByRole("button", { name: "Summary" })).toBeInTheDocument();
  });

  it("offers a client seat no additions", async () => {
    renderDrawer({ candidate: yasmin, company: null, canWrite: false });

    expect(screen.queryByRole("group", { name: "Add to the profile" })).not.toBeInTheDocument();
  });

  it("gives a client seat the profile alone, with no tab bar and no package", async () => {
    renderDrawer({
      candidate: {
        ...summarised,
        compensation: {
          ...summarised.compensation,
          expectations: { ...UNASKED, expectedTotalPackage: 4_000_000, mobility: "region" },
        },
      },
      company: null,
      canWrite: false,
    });

    expect(screen.queryByRole("tablist", { name: "Executive sections" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: /^Summary/ })).toHaveAttribute("aria-expanded", "true");
    expect(screen.queryByRole("button", { name: /^Compensation/ })).not.toBeInTheDocument();
    expect(screen.queryByText("Expected package")).not.toBeInTheDocument();
    expect(screen.queryByText(/Open within the region/)).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /^Documents/ })).not.toBeInTheDocument();
  });

  it("cuts a long summary to three lines and offers the rest", async () => {
    const scrollHeight = vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(200);
    const clientHeight = vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockReturnValue(60);
    try {
      renderDrawer({ candidate: { ...yasmin, summary: "A long career in GCC finance." }, company: null });

      await userEvent.click(screen.getByRole("button", { name: "See more" }));
      expect(screen.getByRole("button", { name: "See less" })).toHaveAttribute("aria-expanded", "true");
    } finally {
      scrollHeight.mockRestore();
      clientHeight.mockRestore();
    }
  });


  /**
   * The contact details window's two Find buttons. What matters: they exist only where a provider is
   * configured, and a channel already asked offers no second purchase.
   */
  describe("contact lookup", () => {
    const withContacts = (contacts: Partial<Candidate["contacts"]>): Candidate => ({
      ...yasmin,
      contacts: { ...yasmin.contacts, ...contacts },
    });

    beforeEach(() => {
      vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: true, enabled: true });
    });

    it("offers no buttons where the deployment has no contact provider", async () => {
      vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: false, enabled: false });
      renderDrawer({ candidate: yasmin, company: null });

      expect(await screen.findByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
      await openContactDetails();
      expect(screen.queryByRole("button", { name: /Find email/i })).not.toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /Find phone/i })).not.toBeInTheDocument();
    });

    it("keeps the buttons, disabled with the reason, while the workspace's lookup is off", async () => {
      vi.mocked(contactLookupApi.getContactLookupConfig).mockResolvedValue({ offered: true, enabled: false });
      renderDrawer({
        candidate: { ...yasmin, contacts: { ...yasmin.contacts, emails: [] },
          linkedinUrl: "https://linkedin.com/in/yasmin" },
        company: null,
      });

      expect(await screen.findByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
      await openContactDetails();
      const find = await screen.findByRole("button", { name: /Find email/i });
      expect(find).toBeDisabled();
      expect(find.closest("[title]")).toHaveAttribute(
        "title",
        "Contact lookup is turned off for this workspace. An admin can turn it on in Settings → Data & retention.",
      );
      expect(contactLookupApi.findEmail).not.toHaveBeenCalled();
    });

    it("fills the phone row from what the lookup answered", async () => {
      vi.mocked(contactLookupApi.findPhone).mockResolvedValue({
        outcome: "found",
        candidate: withContacts({
          phones: [{ number: "+12065550100", kind: null, verified: false, status: null, source: "contactout", foundAt: "2026-09-16T09:00:00Z" }],
          phonesLookedUpAt: "2026-09-16T09:00:00Z",
          source: "contactout",
        }),
        creditsSpent: 5,
        creditsLeft: 45,
      });
      renderDrawer({ candidate: { ...yasmin, linkedinUrl: "https://linkedin.com/in/yasmin" }, company: null }, LiveDrawer);
      await openContactDetails();

      await userEvent.click(await screen.findByRole("button", { name: /Find phone/i }));

      await waitFor(() => expect(contactLookupApi.findPhone).toHaveBeenCalledWith("p1", "c1"));
      expect(await screen.findByDisplayValue("+12065550100")).toBeInTheDocument();
    });

    it("does not offer a second purchase on a channel the provider had nothing for", async () => {
      renderDrawer({
        candidate: {
          ...withContacts({ emails: [], emailsLookedUpAt: "2026-09-16T09:00:00Z", source: "contactout" }),
          linkedinUrl: "https://linkedin.com/in/yasmin",
        },
        company: null,
      });
      await openContactDetails();

      expect(await screen.findByText(/No email address yet/i)).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /Find email/i })).not.toBeInTheDocument();
      // The other channel is untouched by that: they bill separately.
      expect(await screen.findByRole("button", { name: /Find phone/i })).toBeInTheDocument();
    });

    it("says so when the account is out of credits, and leaves the button pressable", async () => {
      vi.mocked(contactLookupApi.findEmail).mockRejectedValue(
        new ApiRequestError({
          code: "CONTACT_LOOKUP_NO_CREDITS",
          detail: "no credits",
          status: 409,
          correlationId: "x",
        }),
      );
      renderDrawer({
        candidate: { ...yasmin, contacts: { ...yasmin.contacts, emails: [] },
          linkedinUrl: "https://linkedin.com/in/yasmin" },
        company: null,
      });
      await openContactDetails();

      await userEvent.click(await screen.findByRole("button", { name: /Find email/i }));

      expect(await screen.findByText(/used this period's contact lookup credits/i)).toBeInTheDocument();
      expect(screen.getByRole("button", { name: /Find email/i })).toBeEnabled();
    });
  });

  describe("assessment", () => {
    const criterion = (panel: "technical" | "behavioural", name: string, weight: number, maxPoints: number) => ({
      key: `${panel.toUpperCase()}:${name.toLowerCase()}`,
      panel,
      name,
      description: panel === "technical" ? "Treasury at group scale" : null,
      weight,
      weightInPanel: weight,
      maxPoints,
      score: null,
      points: 0,
      evidence: null,
      aiDrafted: false,
      sources: [],
      insufficientEvidence: false,
    });
    const blank: CandidateScorecard = {
      status: "draft",
      version: null,
      overall: 0,
      scoredCount: 0,
      criteriaCount: 2,
      panels: [
        {
          panel: "technical",
          share: 60,
          points: 0,
          average: null,
          scoredCount: 0,
          criteria: [criterion("technical", "Treasury", 100, 60)],
        },
        {
          panel: "behavioural",
          share: 40,
          points: 0,
          average: null,
          scoredCount: 0,
          criteria: [criterion("behavioural", "Leadership", 100, 40)],
        },
      ],
      retired: [],
      report: { careerSummary: null, coreValue: null, concerns: null, workingStyle: null, motivation: null },
      reportAiDrafted: [],
      reportEvidence: {},
      aiDraftedAt: null,
      updatedAt: null,
      updatedByName: null,
      reviewedAt: null,
      reviewedByName: null,
      aiDrafting: "open",
    };

    beforeEach(() => {
      vi.mocked(scorecardApi.getAiDecisions).mockResolvedValue([]);
    });

    it("totals the scores out of 100 as they move, and saves them as a draft from the footer", async () => {
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      vi.mocked(scorecardApi.saveScorecard).mockResolvedValue({ ...blank, version: 0, overall: 42 });
      renderDrawer({ candidate: yasmin, company: null });

      await openTab("Assessment");
      expect(await screen.findByText("0 / 2 criteria scored", { exact: false })).toBeInTheDocument();
      expect(
        screen.getByText(
          "The AI drafts technical scores from the profile, CV, notes and calls, and behavioural scores from notes and calls alone. You review each one.",
        ),
      ).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: "Save draft" })).not.toBeInTheDocument();

      // The first press lands mid-scale; two more make it a 7 — 7/10 of Treasury's 60.
      for (let press = 0; press < 3; press += 1) {
        await userEvent.click(screen.getByRole("button", { name: "Raise Treasury" }));
      }
      expect(screen.getByLabelText("Treasury score")).toHaveTextContent("7");
      expect(screen.getByText("1 / 2 criteria scored", { exact: false })).toBeInTheDocument();
      expect(screen.getAllByText("42").length).toBeGreaterThan(0);

      await userEvent.click(screen.getByRole("button", { name: "Save draft" }));

      await waitFor(() => expect(scorecardApi.saveScorecard).toHaveBeenCalled());
      expect(vi.mocked(scorecardApi.saveScorecard).mock.calls[0][2]).toEqual({
        version: null,
        markReviewed: false,
        report: blank.report,
        scores: [
          { panel: "technical", name: "Treasury", score: 7, evidence: null },
          { panel: "behavioural", name: "Leadership", score: null, evidence: null },
        ],
      });
    });

    it("folds the next action to one square beside the Assessment tab's own buttons", async () => {
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      renderDrawer({ candidate: yasmin, company: null });

      await openTab("Assessment");
      expect(await screen.findByRole("button", { name: "Submit assessment" })).toBeInTheDocument();
      const footer = screen.getByRole("contentinfo");
      expect(await within(footer).findByRole("button", { name: "Set next action" })).toBeInTheDocument();
      expect(within(footer).queryByText("No next action for Yasmin")).toBeNull();

      await openTab("Notes");
      expect(screen.queryByRole("button", { name: "Submit assessment" })).not.toBeInTheDocument();
    });

    it("says a teammate saved first rather than overwriting them", async () => {
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      vi.mocked(scorecardApi.saveScorecard).mockRejectedValue(
        new ApiRequestError({ code: "CANDIDATE_ASSESSMENT_STALE", detail: "stale", status: 409, correlationId: "x" }),
      );
      renderDrawer({ candidate: yasmin, company: null });

      await openTab("Assessment");
      await userEvent.click(await screen.findByRole("button", { name: "Raise Leadership" }));
      await userEvent.click(screen.getByRole("button", { name: "Submit assessment" }));
      const confirm = await screen.findByRole("dialog", { name: "Submit assessment" });
      await userEvent.click(within(confirm).getByRole("button", { name: "Submit assessment" }));

      expect(await screen.findByRole("alert")).toHaveTextContent(/saved this assessment after you opened it/);
      expect(screen.getByLabelText("Leadership score")).toHaveTextContent("5");
    });

    it("drafts the open scores with AI, opens the review, marks each an AI draft until a person acts, and holds off while changes are unsaved", async () => {
      const drafted: CandidateScorecard = {
        ...blank,
        version: 1,
        aiDraftedAt: "2026-10-14T10:00:00Z",
        panels: [
          {
            ...blank.panels[0],
            criteria: [
              {
                ...criterion("technical", "Treasury", 100, 60),
                score: 8,
                evidence: "Ran group treasury",
                aiDrafted: true,
              },
            ],
          },
          blank.panels[1],
        ],
        report: { ...blank.report, concerns: "Reporting unproven" },
        reportAiDrafted: ["concerns"],
      };
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      vi.mocked(scorecardApi.assessWithAi).mockResolvedValue(drafted);
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      await userEvent.click(await screen.findByRole("button", { name: "Raise Leadership" }));
      expect(screen.getByRole("button", { name: "Assess with AI" })).toBeDisabled();
      await userEvent.click(screen.getByRole("button", { name: "Discard" }));

      await userEvent.click(screen.getByRole("button", { name: "Assess with AI" }));

      await waitFor(() => expect(scorecardApi.assessWithAi).toHaveBeenCalledWith("p1", "c1"));
      const review = await screen.findByRole("dialog", { name: "Review AI drafts" });
      expect(within(review).getByRole("region", { name: "Technical" })).toHaveTextContent("Treasury");
      expect(within(review).getByRole("region", { name: "Assessment report" })).toHaveTextContent("Reporting unproven");
      await userEvent.click(within(review).getByRole("button", { name: "Not now" }));

      expect(screen.queryByRole("dialog", { name: "Review AI drafts" })).not.toBeInTheDocument();
      expect(scorecardApi.saveScorecard).not.toHaveBeenCalled();
      expect(screen.getByLabelText("Treasury score")).toHaveTextContent("8");
      expect(screen.getByText(/^AI drafted/)).toBeInTheDocument();
      expect(screen.getByText("AI draft")).toBeInTheDocument();
      expect(screen.getByText("2 AI drafts need your decision")).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "Review 2 AI drafts" })).toBeInTheDocument();

      await userEvent.click(screen.getByRole("button", { name: "Lower Treasury" }));
      expect(screen.queryByText("AI draft")).not.toBeInTheDocument();
      expect(screen.getByText("Edited · not saved")).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "Review 1 AI draft" })).toBeInTheDocument();

      await userEvent.click(screen.getByRole("radio", { name: "Assessment report" }));
      expect(screen.getByText("AI draft")).toBeInTheDocument();
    });

    it("names what each drafted score and section rests on, until a person changes it", async () => {
      const call = { kind: "transcript" as const, refId: "m1", label: "Call", at: "2026-09-14T10:00:00Z" };
      const sourced: CandidateScorecard = {
        ...blank,
        version: 1,
        aiDraftedAt: "2026-10-14T10:00:00Z",
        panels: [
          {
            ...blank.panels[0],
            criteria: [
              {
                ...criterion("technical", "Treasury", 100, 60),
                score: 8,
                evidence: "Ran group treasury",
                aiDrafted: true,
                sources: [
                  { kind: "document", refId: "d1", label: "CV · Fatima_CV.pdf", at: "2026-03-12T08:00:00Z" },
                  { kind: "profile", refId: null, label: "LinkedIn profile", at: null },
                ],
              },
            ],
          },
          {
            ...blank.panels[1],
            criteria: [
              { ...criterion("behavioural", "Leadership", 100, 40), score: 7, aiDrafted: true, sources: [call] },
            ],
          },
        ],
        report: { ...blank.report, motivation: "Wants group scope." },
        reportAiDrafted: ["motivation"],
        reportEvidence: { motivation: { sources: [call], insufficientEvidence: false } },
      };
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(sourced);
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      await userEvent.click(await screen.findByRole("button", { name: /^Treasury/ }));
      await userEvent.click(screen.getByRole("button", { name: /^Leadership/ }));
      const lists = screen.getAllByRole("list", { name: "Sources" });
      expect(within(lists[0]).getAllByRole("listitem").map((chip) => chip.textContent)).toEqual([
        "CV · Fatima_CV.pdf · 12 Mar 2026",
        "LinkedIn profile",
      ]);
      expect(within(lists[1]).getByRole("listitem")).toHaveTextContent(/^Call · 14 Sep 2026$/);

      await userEvent.click(screen.getByRole("button", { name: "Lower Treasury" }));
      expect(screen.getAllByRole("list", { name: "Sources" })).toHaveLength(1);

      await userEvent.click(screen.getByRole("radio", { name: "Assessment report" }));
      await userEvent.click(screen.getByRole("button", { name: /^Motivation for the role/ }));
      expect(screen.getByRole("list", { name: "Sources" })).toHaveTextContent("Call · 14 Sep 2026");
    });

    it("draws a behavioural score and section the AI had no note or call for as insufficient evidence", async () => {
      const lacking: CandidateScorecard = {
        ...blank,
        version: 1,
        aiDraftedAt: "2026-10-14T10:00:00Z",
        panels: [
          blank.panels[0],
          {
            ...blank.panels[1],
            criteria: [{ ...criterion("behavioural", "Leadership", 100, 40), insufficientEvidence: true }],
          },
        ],
        reportEvidence: { workingStyle: { sources: [], insufficientEvidence: true } },
      };
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(lacking);
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      expect(
        await screen.findByText(
          "Insufficient evidence — add a note or log a call to score this. Uncava does not score behaviour from a career history.",
        ),
      ).toBeInTheDocument();
      expect(screen.getByLabelText("Leadership score")).toHaveTextContent("—");
      expect(screen.getByRole("button", { name: "Lower Leadership" })).toBeDisabled();
      expect(screen.queryByRole("list", { name: "Sources" })).not.toBeInTheDocument();

      await userEvent.click(screen.getByRole("button", { name: "Raise Leadership" }));
      expect(screen.getByLabelText("Leadership score")).toHaveTextContent("1");
      expect(screen.queryByText(/^Insufficient evidence — add a note or log a call to score this/)).toBeNull();

      await userEvent.click(screen.getByRole("radio", { name: "Assessment report" }));
      expect(
        screen.getByText(
          "Insufficient evidence — add a note or log a call to draft this. Uncava does not score behaviour from a career history.",
        ),
      ).toBeInTheDocument();
    });

    it("holds the tab still while the AI drafts, so nothing typed meanwhile is lost to its answer", async () => {
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      vi.mocked(scorecardApi.assessWithAi).mockReturnValue(new Promise(() => {}));
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      await userEvent.click(await screen.findByRole("button", { name: "Assess with AI" }));

      expect(await screen.findByText("The AI is reading the profile, notes, calls and documents…")).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "Raise Treasury" })).toBeDisabled();
      expect(screen.getByRole("button", { name: "Submit assessment" })).toBeDisabled();
    });

    it("offers nothing to draft once every score and section is the team's", async () => {
      const allTheirs: CandidateScorecard = {
        ...blank,
        version: 2,
        panels: blank.panels.map((panel) => ({
          ...panel,
          criteria: panel.criteria.map((one) => ({ ...one, score: 7 })),
        })),
        report: { careerSummary: "a", coreValue: "b", concerns: "c", workingStyle: "d", motivation: "e" },
        aiDrafting: "nothing_left",
      };
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(allTheirs);
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      expect(await screen.findByRole("button", { name: "Assess with AI" })).toBeDisabled();
      expect(screen.getByText(/nothing is left for the AI to draft/)).toBeInTheDocument();
    });

    it("waits for something new to be filed before the AI drafts again", async () => {
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue({
        ...blank,
        version: 2,
        aiDraftedAt: "2026-10-14T10:00:00Z",
        aiDrafting: "nothing_new",
      });
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      expect(await screen.findByRole("button", { name: "Assess with AI" })).toBeDisabled();
      expect(
        screen.getByText(
          "Nothing new since the AI drafted 14 Oct 2026 — add a note, log a call or upload a document, and it can draft again",
        ),
      ).toBeInTheDocument();
    });

    it("offers no Assess with AI where the workspace has AI-drafted assessments off", async () => {
      vi.mocked(workspaceApi.workspace).mockResolvedValue({
        aiControls: { draftAssessments: false, enrichAutomatically: true },
      } as WorkspaceDetail);
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      expect(await screen.findByText(/AI-drafted assessments are off for this workspace/)).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: "Assess with AI" })).not.toBeInTheDocument();
    });

    it("lays this tab's own changes over a teammate's newer save when reloaded", async () => {
      const theirs: CandidateScorecard = {
        ...blank,
        version: 1,
        panels: [
          { ...blank.panels[0], criteria: [{ ...criterion("technical", "Treasury", 100, 60), score: 6 }] },
          blank.panels[1],
        ],
      };
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      vi.mocked(scorecardApi.saveScorecard)
        .mockRejectedValueOnce(
          new ApiRequestError({ code: "CANDIDATE_ASSESSMENT_STALE", detail: "stale", status: 409, correlationId: "x" }),
        )
        .mockResolvedValue({ ...theirs, version: 2 });
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");
      await userEvent.click(await screen.findByRole("button", { name: "Raise Leadership" }));
      await userEvent.click(screen.getByRole("button", { name: "Save draft" }));
      await screen.findByRole("alert");

      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(theirs);
      await userEvent.click(screen.getByRole("button", { name: "Reload, keeping mine" }));

      await waitFor(() => expect(screen.getByLabelText("Treasury score")).toHaveTextContent("6"));
      expect(screen.getByLabelText("Leadership score")).toHaveTextContent("5");
      await userEvent.click(screen.getByRole("button", { name: "Save draft" }));
      await waitFor(() => expect(scorecardApi.saveScorecard).toHaveBeenCalledTimes(2));
      expect(vi.mocked(scorecardApi.saveScorecard).mock.calls[1][2]).toMatchObject({
        version: 1,
        scores: [
          { panel: "technical", name: "Treasury", score: 6 },
          { panel: "behavioural", name: "Leadership", score: 5 },
        ],
      });
    });

    it("lets go of an unsaved draft kept before it recorded what it started from", async () => {
      sessionStorage.setItem(
        "lm.scorecard-draft.c1",
        JSON.stringify({ baseVersion: null, scores: {}, report: blank.report }),
      );
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue(blank);
      renderDrawer({ candidate: yasmin, company: null });
      await openTab("Assessment");

      expect(await screen.findByRole("button", { name: "Assess with AI" })).toBeEnabled();
      expect(screen.queryByText("Your unsaved changes from earlier are back.")).not.toBeInTheDocument();
      sessionStorage.clear();
    });

    describe("the review of AI drafts", () => {
      const yara = { decidedByName: "Yara Haddad", decidedAt: "2026-10-14T10:00:00Z", draftedAt: "2026-10-13T09:00:00Z" };
      const drafted: CandidateScorecard = {
        ...blank,
        version: 3,
        aiDraftedAt: "2026-10-13T09:00:00Z",
        panels: [
          {
            ...blank.panels[0],
            criteria: [
              { ...criterion("technical", "Treasury", 100, 60), score: 8, evidence: "Ran group treasury", aiDrafted: true },
            ],
          },
          blank.panels[1],
        ],
        report: { ...blank.report, concerns: "Reporting unproven" },
        reportAiDrafted: ["concerns"],
      };
      const treasuryKept: AssessmentAiDecision = {
        key: "TECHNICAL:treasury",
        panel: "technical",
        criterion: "Treasury",
        section: null,
        outcome: "kept",
        aiScore: 8,
        finalScore: 8,
        ...yara,
      };
      const openReview = async (pending: number) => {
        await userEvent.click(await screen.findByRole("button", { name: `Review ${pending} AI drafts` }));
        return screen.findByRole("dialog", { name: "Review AI drafts" });
      };

      it("keeps, changes or clears each draft, and writes them all in one save that may submit once every one is decided", async () => {
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue(drafted);
        vi.mocked(scorecardApi.saveScorecard).mockResolvedValue({
          ...drafted,
          status: "reviewed",
          version: 4,
          panels: [{ ...drafted.panels[0], criteria: [{ ...drafted.panels[0].criteria[0], aiDrafted: false }] }, blank.panels[1]],
          report: blank.report,
          reportAiDrafted: [],
          reviewedByName: "Yara Haddad",
          reviewedAt: "2026-10-14T10:00:00Z",
        });
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");
        const review = await openReview(2);

        expect(within(review).getByText("0 of 2 decided")).toBeInTheDocument();
        expect(within(review).getByRole("button", { name: "Save decisions" })).toBeDisabled();
        expect(within(review).queryByRole("button", { name: "Save & submit" })).not.toBeInTheDocument();

        await userEvent.click(within(review).getByRole("button", { name: "Keep Treasury" }));
        expect(within(review).getByRole("button", { name: "Keep Treasury" })).toHaveAttribute("aria-pressed", "true");
        expect(within(review).getByRole("button", { name: "Save 1 decision" })).toBeEnabled();
        await userEvent.click(within(review).getByRole("button", { name: "Clear Concerns / areas to probe" }));
        expect(within(review).getByText("2 of 2 decided")).toBeInTheDocument();
        await userEvent.click(within(review).getByRole("button", { name: "Save & submit" }));

        await waitFor(() => expect(scorecardApi.saveScorecard).toHaveBeenCalledTimes(1));
        expect(vi.mocked(scorecardApi.saveScorecard).mock.calls[0][2]).toEqual({
          version: 3,
          markReviewed: true,
          keep: ["TECHNICAL:treasury"],
          report: { ...blank.report, concerns: "" },
          scores: [
            { panel: "technical", name: "Treasury", score: 8, evidence: "Ran group treasury" },
            { panel: "behavioural", name: "Leadership", score: null, evidence: null },
          ],
        });
        await waitFor(() => expect(screen.queryByRole("dialog", { name: "Review AI drafts" })).not.toBeInTheDocument());
        const footer = screen.getByRole("contentinfo");
        expect(within(footer).getByText(/Yara Haddad/)).toBeInTheDocument();
        expect(screen.queryByRole("button", { name: "Submit assessment" })).not.toBeInTheDocument();
      });

      it("decides by keyboard, and a changed score is saved as the person's own", async () => {
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue(drafted);
        vi.mocked(scorecardApi.saveScorecard).mockResolvedValue({ ...drafted, version: 4 });
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");
        const review = await openReview(2);

        await userEvent.keyboard("c");
        await userEvent.click(within(review).getByRole("button", { name: "Lower Treasury" }));
        const rationale = within(review).getByRole("textbox", { name: "Your rationale for Treasury" });
        await userEvent.clear(rationale);
        await userEvent.type(rationale, "Group treasury, no capital markets");
        expect(within(review).getByText("1 of 2 decided")).toBeInTheDocument();
        await userEvent.click(within(review).getByRole("button", { name: "Save 1 decision" }));

        await waitFor(() => expect(scorecardApi.saveScorecard).toHaveBeenCalledTimes(1));
        expect(vi.mocked(scorecardApi.saveScorecard).mock.calls[0][2]).toEqual({
          version: 3,
          markReviewed: false,
          report: drafted.report,
          scores: [
            { panel: "technical", name: "Treasury", score: 7, evidence: "Group treasury, no capital markets" },
            { panel: "behavioural", name: "Leadership", score: null, evidence: null },
          ],
        });
      });

      it("writes nothing when closed with Not now", async () => {
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue(drafted);
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");
        const review = await openReview(2);

        await userEvent.keyboard("k");
        expect(within(review).getByText("1 of 2 decided")).toBeInTheDocument();
        await userEvent.click(within(review).getByRole("button", { name: "Not now" }));

        expect(screen.queryByRole("dialog", { name: "Review AI drafts" })).not.toBeInTheDocument();
        expect(scorecardApi.saveScorecard).not.toHaveBeenCalled();
        expect(screen.getByRole("button", { name: "Review 2 AI drafts" })).toBeInTheDocument();
        expect(screen.queryByRole("button", { name: "Submit assessment" })).not.toBeInTheDocument();
      });

      it("flags a 0 the AI scored while citing sources", async () => {
        const zero: CandidateScorecard = {
          ...drafted,
          panels: [
            {
              ...drafted.panels[0],
              criteria: [
                {
                  ...drafted.panels[0].criteria[0],
                  score: 0,
                  sources: [{ kind: "profile", refId: null, label: "LinkedIn profile", at: null }],
                },
              ],
            },
            blank.panels[1],
          ],
        };
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue(zero);
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");
        const review = await openReview(2);

        expect(within(review).getByText(/^Scored 0 while citing sources/)).toBeInTheDocument();
        await userEvent.click(within(review).getByRole("button", { name: "Clear Treasury" }));
        expect(within(review).queryByText(/^Scored 0 while citing sources/)).not.toBeInTheDocument();
      });

      it("asks once before submitting, then shows who reviewed it rather than a button to press again", async () => {
        const decided: CandidateScorecard = {
          ...blank,
          version: 5,
          panels: [
            { ...blank.panels[0], criteria: [{ ...criterion("technical", "Treasury", 100, 60), score: 7 }] },
            blank.panels[1],
          ],
        };
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue(decided);
        vi.mocked(scorecardApi.saveScorecard).mockResolvedValue({
          ...decided,
          status: "reviewed",
          version: 6,
          reviewedByName: "Yara Haddad",
          reviewedAt: "2026-10-14T10:00:00Z",
        });
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");

        expect(screen.queryByText(/need your decision/)).not.toBeInTheDocument();
        await userEvent.click(await screen.findByRole("button", { name: "Submit assessment" }));
        const confirm = await screen.findByRole("dialog", { name: "Submit assessment" });
        expect(confirm).toHaveTextContent("42 / 100 overall");
        expect(confirm).toHaveTextContent("1 of 2 criteria scored");
        await userEvent.click(within(confirm).getByRole("button", { name: "Submit assessment" }));

        await waitFor(() => expect(scorecardApi.saveScorecard).toHaveBeenCalledTimes(1));
        expect(vi.mocked(scorecardApi.saveScorecard).mock.calls[0][2]).toMatchObject({ version: 5, markReviewed: true });
        await waitFor(() =>
          expect(screen.queryByRole("button", { name: "Submit assessment" })).not.toBeInTheDocument(),
        );
        expect(within(screen.getByRole("contentinfo")).getByText(/Yara Haddad/)).toBeInTheDocument();
      });

      it("logs what the AI drafted against what the team kept, staff-only", async () => {
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue({ ...drafted, panels: blank.panels });
        vi.mocked(scorecardApi.getAiDecisions).mockResolvedValue([
          { ...treasuryKept, outcome: "changed", aiScore: 6, finalScore: 7 },
          {
            key: "report:careerSummary",
            panel: null,
            criterion: null,
            section: "careerSummary",
            outcome: "cleared",
            aiScore: null,
            finalScore: null,
            ...yara,
          },
          {
            key: "BEHAVIOURAL:leadership",
            panel: "behavioural",
            criterion: "Leadership",
            section: null,
            outcome: "scored",
            aiScore: null,
            finalScore: 4,
            ...yara,
          },
        ]);
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");

        const log = await screen.findByRole("region", { name: "AI decisions" });
        const lines = await within(log).findAllByRole("listitem");
        expect(lines.map((line) => line.textContent)).toEqual([
          "Treasury · AI 6 → 7 · Changed · Yara Haddad · 14 Oct",
          "Career summary · AI draft → removed · Cleared · Yara Haddad · 14 Oct",
        ]);
        expect(within(log).getByText("2 of 3 AI drafts decided")).toBeInTheDocument();
        expect(within(log).getByText("Only your team sees this log.")).toBeInTheDocument();
        await userEvent.click(screen.getByRole("button", { name: /^Leadership/ }));
        expect(screen.getByText("Scored by Yara Haddad · 14 Oct 2026")).toBeInTheDocument();
        expect(screen.getByText("Your team sees this assessment; client contacts never do.")).toBeInTheDocument();
      });

      it("says no draft has been decided yet", async () => {
        vi.mocked(scorecardApi.getScorecard).mockResolvedValue(drafted);
        renderDrawer({ candidate: yasmin, company: null });
        await openTab("Assessment");

        const log = await screen.findByRole("region", { name: "AI decisions" });
        expect(within(log).getByText("0 of 2 AI drafts decided")).toBeInTheDocument();
        expect(within(log).getByText("No AI draft kept, changed or cleared yet.")).toBeInTheDocument();
      });
    });

    it("points to the brief when it has nothing to score against", async () => {
      vi.mocked(scorecardApi.getScorecard).mockResolvedValue({ ...blank, criteriaCount: 0, panels: [] });
      renderDrawer({ candidate: yasmin, company: null });

      await openTab("Assessment");
      expect(await screen.findByRole("link", { name: /Open the brief's criteria/ })).toHaveAttribute(
        "href",
        "/projects/p1?step=assessment",
      );
    });
  });
});
