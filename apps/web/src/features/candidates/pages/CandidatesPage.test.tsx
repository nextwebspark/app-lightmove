import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, useLocation, useNavigate } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui";
import { saveBlob } from "../../../lib/saveBlob";
import { aUser, aWorkspace } from "../../../test/fixtures/user";
import type { User } from "../../auth/api/types";
import * as projectsApi from "../../projects/api/projectsApi";
import type { Project } from "../../projects/api/types";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import * as candidatePrivacyApi from "../api/candidatePrivacyApi";
import type { CandidatePrivacySettings } from "../api/candidatePrivacyApi";
import * as dataProtectionApi from "../api/dataProtectionApi";
import * as poolApi from "../api/poolApi";
import * as tasksApi from "../../tasks/api/tasksApi";
import type { CandidateTag, PersonNote, PersonRecord, PoolPage, PoolRow } from "../api/types";
import { CandidatesPage } from "./CandidatesPage";
import { typeInto } from "../../../test/noteEditor";

vi.mock("../api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/poolApi")>()),
  listPool: vi.fn(),
  exportPool: vi.fn(),
  exportPeople: vi.fn(),
  poolCount: vi.fn(),
  getPerson: vi.fn(),
  setOwner: vi.fn(),
  setDoNotContact: vi.fn(),
  setProcessingRestriction: vi.fn(),
  exportSubjectAccess: vi.fn(),
  getSubjectAccessPreview: vi.fn(),
  tagPerson: vi.fn(),
  untagPerson: vi.fn(),
  retagPeople: vi.fn(),
  assignOwners: vi.fn(),
  addToPosition: vi.fn(),
  getPoolNotes: vi.fn(),
  writePoolNote: vi.fn(),
  removePoolNote: vi.fn(),
  restorePoolNote: vi.fn(),
  getPersonHistory: vi.fn(),
  getActivityFeed: vi.fn(),
  tagCatalog: vi.fn(),
  createTag: vi.fn(),
}));
vi.mock("../api/candidatePrivacyApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/candidatePrivacyApi")>()),
  getCandidatePrivacy: vi.fn(),
}));
vi.mock("../api/dataProtectionApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/dataProtectionApi")>()),
  getDataProtectionConfig: vi.fn(),
}));
vi.mock("../../workspace/api/workspaceApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../workspace/api/workspaceApi")>()),
  members: vi.fn(),
}));
vi.mock("../../projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../projects/api/projectsApi")>()),
  projects: vi.fn(),
}));
vi.mock("../../tasks/api/tasksApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../tasks/api/tasksApi")>()),
  getCandidateTasks: vi.fn(),
}));
vi.mock("../../../lib/saveBlob", () => ({ saveBlob: vi.fn() }));

let currentUser: User = aUser();
vi.mock("../../auth/AuthProvider", () => ({ useAuth: () => ({ user: currentUser }) }));

const openToWork: CandidateTag = { id: "t1", label: "Open to work", colour: "green", retired: false, holders: 1 };
const referral: CandidateTag = { id: "t2", label: "Referral", colour: "violet", retired: false, holders: 0 };

const cfo: Project = {
  id: "p1",
  clientId: "c1",
  clientName: "Finance",
  clientLogoUrl: null,
  positionTitle: "Chief Financial Officer",
  stage: "MAPPING",
  health: "OK",
  targetDate: null,
  projectType: "SEARCH",
  startDate: null,
  deliveryDate: null,
  mappingTargetDate: null,
  team: [],
  representatives: [],
  companies: 0,
  candidates: 0,
  mappedCandidates: 0,
  engagedCandidates: 0,
  mappedCompanies: 0,
  createdAt: "2026-07-13T10:00:00Z",
  archivedAt: null,
  archivedByName: null,
};

const fatima: PoolRow = {
  personId: "person-1",
  fullName: "Fatima Al Mazrouei",
  title: "Group CFO",
  companyName: "Aldar Properties",
  companyLogoUrl: "https://logos.example/aldar.png",
  locationCity: "Abu Dhabi",
  locationCountry: "United Arab Emirates",
  linkedinUrl: "https://www.linkedin.com/in/fatima-al-mazrouei",
  enrichedAt: null,
  doNotContact: false,
  yearsExperience: 18,
  seniority: "C-Suite",
  source: "manual",
  createdAt: "2026-08-01T10:00:00Z",
  careerRoles: 4,
  hasEmail: true,
  hasPhone: false,
  positions: [
    {
      candidateId: "c1",
      projectId: "p1",
      positionTitle: "Chief Financial Officer",
      status: "engaged",
      addedByUserId: "u1",
      addedByName: null,
      addedAt: "2026-09-01T10:00:00Z",
      source: "manual",
      workable: false,
    },
  ],
  tagIds: ["t1"],
  ownerUserId: null,
  lastActivity: {
    id: 9,
    kind: "STATUS_CHANGED",
    occurredAt: "2026-09-20T10:00:00Z",
    actorUserId: "u1",
    actorName: "Alok Kumar",
    actorAvatarUrl: null,
    personId: "person-1",
    personName: "Fatima Al Mazrouei",
    projectId: "p1",
    projectTitle: "Chief Financial Officer",
    details: { from: "contacted", to: "engaged" },
    noteExcerpt: null,
    noteEditedAt: null,
    noteEditedByName: null,
  },
  consentTone: null,
};

const rajesh: PoolRow = {
  ...fatima,
  personId: "person-2",
  fullName: "Rajesh Menon",
  title: "Finance Director",
  companyName: "Emaar",
  companyLogoUrl: null,
  doNotContact: true,
  tagIds: [],
  positions: [],
  lastActivity: null,
};

const page = (people: PoolRow[]): PoolPage => ({
  people,
  totalCount: people.length,
  viewCounts: {
    all: 2,
    mine: 0,
    active: 1,
    unplaced: 1,
    not_notified: 0,
    notice_outdated: 0,
  },
  poolSize: 2,
  countries: ["United Arab Emirates"],
});

const record: PersonRecord = {
  personId: "person-1",
  fullName: "Fatima Al Mazrouei",
  title: "Group CFO",
  companyName: "Aldar Properties",
  seniority: null,
  linkedinUrl: null,
  enrichedAt: null,
  locationCity: "Abu Dhabi",
  locationCountry: "United Arab Emirates",
  localNational: null,
  nationality: null,
  gender: null,
  yearsExperience: null,
  summary: null,
  compensation: {
    currency: null,
    baseSalary: null,
    bonus: null,
    allowances: null,
    longTermIncentive: null,
    noticePeriod: null,
    allowanceLines: [],
    longTermIncentiveTypes: [],
    expectations: null,
  },
  career: [],
  contacts: { emails: [], phones: [], emailsLookedUpAt: null, phonesLookedUpAt: null, source: null },
  positions: fatima.positions,
  ownerUserId: null,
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
    consents: [],
    consentWarning: false,
    standing: { tone: "no_consent", reviewFrom: null, heldWhileOpen: false, choice: "none", thisRolePositionIds: [] },
  },
  tagIds: ["t1"],
  source: "manual",
  addedAt: "2026-09-01T10:00:00Z",
  addedByUserId: "u1",
  addedByName: "Alok Kumar",
};

const TRACKING_FIRM: CandidatePrivacySettings = {
  controllerName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  noticeUrl: "https://meridian.example/privacy",
  defaultLawfulBasis: "legitimate_interest",
  readyForNotices: true,
  privacyMode: "consent",
  keepOnFile: true,
  keepOnFileMonths: 36,
  shareWithClient: true,
  marketing: false,
  renewalDaysBefore: 30,
  readyForConsent: true,
  jurisdiction: null,
  consentRequired: false,
  consentRequiredJurisdictions: [],
  noticeVersion: "2026-09",
  trackConsent: true,
  usesStandardNotice: false,
  standardNoticeUrl: "https://app.uncava.test/privacy-notice/0123456789abcdef0123456789abcdef",
};

function Where() {
  const { search } = useLocation();
  const navigate = useNavigate();
  return (
    <>
      <output aria-label="Address">{search}</output>
      <button type="button" onClick={() => navigate(-1)}>
        Browser back
      </button>
    </>
  );
}

function renderPage(path = "/candidates") {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ToastProvider>
          <CandidatesPage />
          <Where />
        </ToastProvider>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe("CandidatesPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    currentUser = aUser();
    vi.mocked(dataProtectionApi.getDataProtectionConfig).mockResolvedValue({ enabled: true });
    vi.mocked(poolApi.listPool).mockResolvedValue(page([fatima, rajesh]));
    vi.mocked(poolApi.poolCount).mockResolvedValue(2);
    vi.mocked(poolApi.tagCatalog).mockResolvedValue([openToWork, referral]);
    vi.mocked(workspaceApi.members).mockResolvedValue([
      {
        memberId: "m1",
        userId: "u1",
        fullName: "Alok Kumar",
        email: "alok@nextwebspark.com",
        title: null,
        avatarUrl: null,
        roles: ["ADMIN"],
        joinedAt: null,
      },
    ]);
    vi.mocked(projectsApi.projects).mockResolvedValue([cfo]);
    vi.mocked(poolApi.getPerson).mockResolvedValue(record);
    vi.mocked(poolApi.getPoolNotes).mockResolvedValue([]);
    vi.mocked(poolApi.getPersonHistory).mockResolvedValue({ entries: [], truncated: false });
    vi.mocked(poolApi.getActivityFeed).mockResolvedValue({ entries: [], nextCursor: null });
  });

  it("lists the pool with each person's positions, tags and latest line", async () => {
    renderPage();

    expect((await screen.findAllByText("Fatima Al Mazrouei")).length).toBeGreaterThan(0);
    expect(screen.getAllByText("Group CFO").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Aldar Properties").length).toBeGreaterThan(0);
    expect(document.querySelector('img[src="https://logos.example/aldar.png"]')).not.toBeNull();
    expect(screen.getAllByText("18 yrs · 4 roles").length).toBeGreaterThan(0);
    expect(screen.getAllByTitle("An email on file").length).toBeGreaterThan(0);
    expect(screen.getAllByRole("link", { name: /LinkedIn/ }).length).toBeGreaterThan(0);
    expect(screen.getAllByText("Chief Financial Officer · Engaged").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Open to work").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Marked Engaged on Chief Financial Officer").length).toBeGreaterThan(0);
    expect(screen.getAllByText("Do not contact").length).toBeGreaterThan(0);
    expect(screen.queryByRole("group", { name: "Quick views" })).not.toBeInTheDocument();
    expect(screen.getByText("2 of 2 people")).toBeInTheDocument();
  });

  it("asks the server again for a Show filter, a column filter or a sort, never filtering what it already has", async () => {
    renderPage();
    const grid = await screen.findByRole("table", { name: "Candidates" });
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("button", { name: "Filter" }));
    await userEvent.click(screen.getByRole("button", { name: "Add filter" }));
    await userEvent.click(
      within(screen.getByRole("group", { name: "Choose a column to filter" })).getByRole("button", { name: "Show" }),
    );
    await userEvent.click(screen.getByRole("checkbox", { name: "Owned by me" }));
    await userEvent.keyboard("{Escape}");
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ view: "mine" }),
        0,
        50,
        expect.anything(),
      ),
    );

    await userEvent.click(within(grid).getByRole("button", { name: "Tags column menu" }));
    await userEvent.click(await screen.findByRole("checkbox", { name: "Referral" }));
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ view: "mine", tagIds: ["t2"] }),
        0,
        50,
        expect.anything(),
      ),
    );
    expect(screen.getByRole("button", { name: "Filter, 2 applied" })).toBeInTheDocument();
  });

  it("filters every column from its header menu, typed ones once the typing settles", async () => {
    renderPage();
    const grid = await screen.findByRole("table", { name: "Candidates" });
    await screen.findAllByText("Fatima Al Mazrouei");
    expect(screen.queryByRole("region", { name: "Filters" })).not.toBeInTheDocument();

    await userEvent.click(within(grid).getByRole("button", { name: "Company column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by company" }), "Aldar");
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ company: "Aldar" }),
        0,
        50,
        expect.anything(),
      ),
    );
    await userEvent.keyboard("{Escape}");

    await userEvent.click(within(grid).getByRole("button", { name: "Positions column menu" }));
    await userEvent.click(await screen.findByRole("checkbox", { name: "Chief Financial Officer" }));
    await userEvent.keyboard("{Escape}");
    await userEvent.click(within(grid).getByRole("button", { name: "Experience column menu" }));
    await userEvent.click(await screen.findByRole("checkbox", { name: "15–20 yrs" }));
    await userEvent.click(screen.getByRole("checkbox", { name: "20+ yrs" }));
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ company: "Aldar", positions: ["p1"], experience: ["15to20", "20plus"] }),
        0,
        50,
        expect.anything(),
      ),
    );
    expect(screen.getByRole("button", { name: "Filter, 3 applied" })).toBeInTheDocument();
  });

  it("keeps a typed column filter in force across a visit to Activity", async () => {
    renderPage();
    const grid = await screen.findByRole("table", { name: "Candidates" });
    await screen.findAllByText("Fatima Al Mazrouei");
    await userEvent.click(within(grid).getByRole("button", { name: "Company column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by company" }), "Aldar");
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ company: "Aldar" }),
        0,
        50,
        expect.anything(),
      ),
    );
    await userEvent.keyboard("{Escape}");

    await userEvent.click(screen.getByRole("radio", { name: "Activity" }));
    await userEvent.click(await screen.findByRole("radio", { name: "People" }));
    await screen.findByRole("table", { name: "Candidates" });
    // Past the debounce, which is where an empty box used to write the filter away.
    await new Promise((resolve) => setTimeout(resolve, 400));
    expect(poolApi.listPool).toHaveBeenLastCalledWith(
      expect.objectContaining({ company: "Aldar" }),
      0,
      50,
      expect.anything(),
    );
    expect(screen.getByRole("button", { name: "Filter, 1 applied" })).toBeInTheDocument();
  });

  it("offers stage and status as one Status list, a stage as every status under it", async () => {
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("button", { name: "Filter" }));
    await userEvent.click(screen.getByRole("button", { name: "Add filter" }));
    await userEvent.click(
      within(screen.getByRole("group", { name: "Choose a column to filter" })).getByRole("button", { name: "Status" }),
    );
    await userEvent.click(await screen.findByRole("checkbox", { name: "Engaged" }));
    await userEvent.click(screen.getByRole("checkbox", { name: "All Interested" }));
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ statuses: ["engaged"], pipelineStages: ["interested"] }),
        0,
        50,
        expect.anything(),
      ),
    );
  });

  it("clears every filter at once from the toolbar, typed and ticked alike", async () => {
    renderPage();
    const grid = await screen.findByRole("table", { name: "Candidates" });
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(within(grid).getByRole("button", { name: "Person column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by person" }), "Fat");
    await userEvent.keyboard("{Escape}");
    await userEvent.click(within(grid).getByRole("button", { name: "Location column menu" }));
    await userEvent.click(await screen.findByRole("checkbox", { name: "United Arab Emirates" }));
    await userEvent.keyboard("{Escape}");
    await userEvent.click(within(grid).getByRole("button", { name: "Owner column menu" }));
    await userEvent.click(await screen.findByRole("checkbox", { name: "Nobody" }));
    await userEvent.keyboard("{Escape}");
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ name: "Fat", countries: ["United Arab Emirates"], owners: ["nobody"] }),
        0,
        50,
        expect.anything(),
      ),
    );

    await userEvent.click(screen.getByRole("button", { name: "Clear all filters" }));
    await waitFor(() =>
      expect(poolApi.listPool).toHaveBeenLastCalledWith(
        expect.objectContaining({ name: "", countries: [], owners: [] }),
        0,
        50,
        expect.anything(),
      ),
    );
    expect(screen.queryByRole("button", { name: "Clear all filters" })).not.toBeInTheDocument();
  });

  it("starts the extra columns hidden and shows one from the Columns menu", async () => {
    renderPage();
    const grid = await screen.findByRole("table", { name: "Candidates" });
    await screen.findAllByText("Fatima Al Mazrouei");
    expect(within(grid).queryByRole("button", { name: "Seniority column menu" })).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: /Columns/ }));
    await userEvent.click(screen.getByRole("checkbox", { name: "Seniority" }));
    expect(await within(grid).findByRole("button", { name: "Seniority column menu" })).toBeInTheDocument();
    expect(within(grid).getAllByText("C-Suite").length).toBeGreaterThan(0);
  });

  it("switches between People and Activity from the toolbar", async () => {
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("radio", { name: "Activity" }));
    expect(await screen.findByText(/Nothing recorded for this filter/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Show Filters" })).not.toBeInTheDocument();
  });

  it("tags the people ticked through the selection bar", async () => {
    vi.mocked(poolApi.retagPeople).mockResolvedValue({ changed: 2 });
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("checkbox", { name: "Select every person shown" }));
    expect(screen.getByRole("region", { name: "2 people selected" })).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Tag" }));
    const dialog = screen.getByRole("dialog", { name: /Tag 2 people/ });
    await userEvent.click(within(dialog).getByRole("checkbox", { name: /Referral/ }));
    await userEvent.click(within(dialog).getByRole("button", { name: "Add 1 tag" }));

    await waitFor(() =>
      expect(poolApi.retagPeople).toHaveBeenCalledWith(["person-1", "person-2"], ["t2"], false),
    );
  });

  it("adds the people ticked to a position, saying who is already in it", async () => {
    vi.mocked(poolApi.addToPosition).mockResolvedValue({ added: 1, alreadyIn: 1, suppressed: 0, restricted: 0 });
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("checkbox", { name: "Select every person shown" }));
    await userEvent.click(screen.getByRole("button", { name: "Add to position" }));
    const dialog = screen.getByRole("dialog", { name: /Add 2 people to a position/ });
    await userEvent.click(within(dialog).getByRole("radio", { name: /Chief Financial Officer/ }));
    expect(within(dialog).getByText(/1 is already in this position and stays as is/)).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole("button", { name: "Add 1 person" }));

    await waitFor(() => expect(poolApi.addToPosition).toHaveBeenCalledWith("p1", ["person-1", "person-2"]));
  });

  it("sets no owner until one is chosen, so opening the dialog cannot clear everyone's", async () => {
    vi.mocked(poolApi.assignOwners).mockResolvedValue({ changed: 2 });
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("checkbox", { name: "Select every person shown" }));
    await userEvent.click(screen.getByRole("button", { name: "Set owner" }));
    const dialog = screen.getByRole("dialog", { name: /Set the owner of 2 people/ });
    const confirm = within(dialog).getByRole("button", { name: "Set owner" });
    expect(confirm).toBeDisabled();
    expect(within(dialog).getByRole("radio", { name: /Nobody/ })).not.toBeChecked();

    await userEvent.click(within(dialog).getByRole("radio", { name: /Alok Kumar/ }));
    await userEvent.click(confirm);
    await waitFor(() => expect(poolApi.assignOwners).toHaveBeenCalledWith(["person-1", "person-2"], "u1"));
  });

  it("starts a cancelled dialog afresh", async () => {
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("checkbox", { name: "Select every person shown" }));
    await userEvent.click(screen.getByRole("button", { name: "Tag" }));
    await userEvent.click(
      within(screen.getByRole("dialog", { name: /Tag 2 people/ })).getByRole("checkbox", { name: /Referral/ }),
    );
    await userEvent.click(within(screen.getByRole("dialog", { name: /Tag 2 people/ })).getByRole("button", { name: "Cancel" }));
    await userEvent.click(screen.getByRole("button", { name: "Tag" }));

    expect(
      within(screen.getByRole("dialog", { name: /Tag 2 people/ })).getByRole("checkbox", { name: /Referral/ }),
    ).not.toBeChecked();
  });

  it("offers only the positions the viewer can work on", async () => {
    currentUser = aUser({ workspace: aWorkspace({ roles: ["MEMBER"] }) });
    vi.mocked(projectsApi.projects).mockResolvedValue([
      { ...cfo, team: [] },
      { ...cfo, id: "p2", positionTitle: "Chief People Officer", team: [
          {
            memberId: "m1",
            userId: "u1",
            fullName: "Alok Kumar",
            avatarUrl: null,
            workspaceRoles: ["MEMBER"],
            projectRoles: ["RESEARCHER"],
          },
        ],
      },
    ]);
    renderPage();
    await screen.findAllByText("Fatima Al Mazrouei");

    await userEvent.click(screen.getByRole("checkbox", { name: "Select every person shown" }));
    await userEvent.click(screen.getByRole("button", { name: "Add to position" }));
    const dialog = screen.getByRole("dialog", { name: /Add 2 people to a position/ });
    expect(within(dialog).getByRole("radio", { name: /Chief People Officer/ })).toBeInTheDocument();
    expect(within(dialog).queryByRole("radio", { name: /Chief Financial Officer/ })).not.toBeInTheDocument();
  });

  it("marks a person do not contact as their objection, after asking, while data protection is on", async () => {
    const marked: PersonRecord = {
      ...record,
      doNotContact: {
        reason: "Objected when contacted, recorded by the team",
        setByUserId: "u1",
        setByName: "Alok Kumar",
        setAt: "2026-09-22T17:05:00Z",
      },
    };
    vi.mocked(poolApi.setDoNotContact).mockResolvedValue(marked);
    vi.mocked(poolApi.getPerson).mockResolvedValueOnce(record).mockResolvedValue(marked);
    renderPage("/candidates?person=person-1");

    expect(await screen.findByRole("heading", { name: "Fatima Al Mazrouei" })).toBeInTheDocument();
    await waitFor(() => expect(dataProtectionApi.getDataProtectionConfig).toHaveBeenCalled());
    await userEvent.click(await screen.findByRole("button", { name: "Do not contact" }));
    const dialog = await screen.findByRole("dialog", { name: "Mark Fatima Al Mazrouei do not contact?" });
    expect(dialog).toHaveTextContent("they join the suppression list");
    expect(poolApi.setDoNotContact).not.toHaveBeenCalled();

    await userEvent.click(within(dialog).getByRole("button", { name: "Mark do not contact" }));

    await waitFor(() => expect(poolApi.setDoNotContact).toHaveBeenCalledWith("person-1", true));
    expect(await screen.findByRole("note")).toHaveTextContent("Objected when contacted, recorded by the team");
  });

  it("marks a person do not contact at once, with the team's reason, while data protection is off", async () => {
    vi.mocked(dataProtectionApi.getDataProtectionConfig).mockResolvedValue({ enabled: false });
    const marked: PersonRecord = {
      ...record,
      doNotContact: {
        reason: "Marked from the candidate drawer.",
        setByUserId: "u1",
        setByName: "Alok Kumar",
        setAt: "2026-09-22T17:05:00Z",
      },
    };
    vi.mocked(poolApi.setDoNotContact).mockResolvedValue(marked);
    vi.mocked(poolApi.getPerson).mockResolvedValueOnce(record).mockResolvedValue(marked);
    renderPage("/candidates?person=person-1");

    expect(await screen.findByRole("heading", { name: "Fatima Al Mazrouei" })).toBeInTheDocument();
    await waitFor(() => expect(dataProtectionApi.getDataProtectionConfig).toHaveBeenCalled());
    await userEvent.click(screen.getByRole("button", { name: "Do not contact" }));

    await waitFor(() =>
      expect(poolApi.setDoNotContact).toHaveBeenCalledWith("person-1", true, "Marked from the candidate drawer."),
    );
    expect(screen.queryByRole("dialog", { name: /do not contact\?/ })).not.toBeInTheDocument();
    expect(await screen.findByRole("note")).toHaveTextContent("Set by Alok Kumar");
  });

  it("shows a restriction with its reason and who set it, and lifts it from the note", async () => {
    const restricted: PersonRecord = {
      ...record,
      processingRestriction: {
        reason: "Asked on 20 Sep what we hold about her.",
        restrictedByUserId: "u1",
        restrictedByName: "Alok Kumar",
        restrictedAt: "2026-09-21T11:20:00Z",
        mayLift: true,
      },
    };
    vi.mocked(poolApi.getPerson).mockResolvedValue(restricted);
    vi.mocked(poolApi.setProcessingRestriction).mockResolvedValue(record);
    renderPage("/candidates?person=person-1");

    const note = await screen.findByRole("note", { name: "Processing restricted" });
    expect(note).toHaveTextContent("Asked on 20 Sep what we hold about her.");
    expect(note).toHaveTextContent("Restricted by Alok Kumar");
    expect(screen.getByText("Processing restricted", { selector: "span" })).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "Lift restriction" }));

    await waitFor(() => expect(poolApi.setProcessingRestriction).toHaveBeenCalledWith("person-1", false));
  });

  it("offers no Lift to a teammate who neither set the restriction nor is an admin", async () => {
    vi.mocked(poolApi.getPerson).mockResolvedValue({
      ...record,
      processingRestriction: {
        reason: "Asked on 20 Sep what we hold about her.",
        restrictedByUserId: "u2",
        restrictedByName: "Sara Al-Mansour",
        restrictedAt: "2026-09-21T11:20:00Z",
        mayLift: false,
      },
    });
    renderPage("/candidates?person=person-1");

    const note = await screen.findByRole("note", { name: "Processing restricted" });
    expect(note).toHaveTextContent("Only Sara Al-Mansour or an admin can lift it.");
    expect(screen.queryByRole("button", { name: "Lift restriction" })).not.toBeInTheDocument();
  });

  it("offers Restrict processing in the person's ⋯ to anyone on the team", async () => {
    renderPage("/candidates?person=person-1");
    await screen.findByRole("heading", { name: "Fatima Al Mazrouei" });

    await userEvent.click(await screen.findByRole("button", { name: "More for Fatima Al Mazrouei" }));
    await userEvent.click(await screen.findByRole("menuitem", { name: /Restrict processing/ }));

    expect(await screen.findByRole("dialog", { name: /Restrict processing for Fatima Al Mazrouei/ })).toBeInTheDocument();
  });

  it("lets an admin export everything held on the person from the ⋯, recorded in the audit log", async () => {
    const zip = new Blob(["zip"], { type: "application/zip" });
    vi.mocked(poolApi.exportSubjectAccess).mockResolvedValue(zip);
    vi.mocked(poolApi.getSubjectAccessPreview).mockResolvedValue({ requestedOn: null });
    renderPage("/candidates?person=person-1");
    await screen.findByRole("heading", { name: "Fatima Al Mazrouei" });

    await userEvent.click(await screen.findByRole("button", { name: "More for Fatima Al Mazrouei" }));
    await userEvent.click(await screen.findByRole("menuitem", { name: /Export personal data/ }));
    const dialog = await screen.findByRole("dialog", { name: /Export everything held on Fatima Al Mazrouei/ });
    expect(within(dialog).getByRole("note")).toHaveTextContent("Check it before you send it.");
    await userEvent.click(within(dialog).getByRole("button", { name: "Download" }));

    await waitFor(() =>
      expect(poolApi.exportSubjectAccess).toHaveBeenCalledWith("person-1", {
        requestReference: null,
        requestReceivedOn: null,
      }),
    );
    expect(saveBlob).toHaveBeenCalledWith(
      zip,
      expect.stringMatching(/^uncava-subject-access-fatima-al-mazrouei-\d{4}-\d{2}-\d{2}\.zip$/),
    );
    expect(await screen.findByText(/Exported everything held on Fatima Al Mazrouei/)).toBeInTheDocument();
  });

  it("offers a member no Export personal data", async () => {
    currentUser = aUser({ workspace: aWorkspace({ roles: ["MEMBER"] }) });
    renderPage("/candidates?person=person-1");
    await screen.findByRole("heading", { name: "Fatima Al Mazrouei" });

    await userEvent.click(await screen.findByRole("button", { name: "More for Fatima Al Mazrouei" }));
    expect(await screen.findByRole("menuitem", { name: /Restrict processing/ })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /Export personal data/ })).not.toBeInTheDocument();
  });

  it("offers neither Restrict processing nor Delete permanently where the deployment holds the controls back", async () => {
    vi.mocked(dataProtectionApi.getDataProtectionConfig).mockResolvedValue({ enabled: false });
    renderPage("/candidates?person=person-1");
    await screen.findByRole("heading", { name: "Fatima Al Mazrouei" });

    await waitFor(() => expect(dataProtectionApi.getDataProtectionConfig).toHaveBeenCalled());
    expect(screen.queryByRole("button", { name: "More for Fatima Al Mazrouei" })).not.toBeInTheDocument();
  });

  it("puts the consent chip in the drawer's header where the firm tracks consent, with no Privacy box or consent menu items", async () => {
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockResolvedValue(TRACKING_FIRM);
    vi.mocked(poolApi.getPerson).mockResolvedValue({
      ...record,
      positions: [{ ...record.positions[0], workable: true }],
      privacy: {
        ...record.privacy,
        consents: [
          {
            id: "k1",
            purpose: "keep_on_file",
            projectId: null,
            status: "given",
            requestedAt: null,
            requestedByName: null,
            requestOpenUntil: null,
            answeredAt: "2026-09-18T16:20:00Z",
            answeredVia: "by_hand",
            validUntil: "2029-09-18T16:20:00Z",
            clientNamed: false,
            channel: "phone",
            evidenceDocumentId: null,
            evidenceText: null,
            noticeVersion: null,
            evidenceNoteId: "n1",
            evidenceDocumentIds: [],
          },
        ],
        standing: { tone: "keep_on_file", reviewFrom: null, heldWhileOpen: false, choice: "all_roles", thisRolePositionIds: [] },
      },
    });
    renderPage("/candidates?person=person-1");
    await screen.findByRole("heading", { name: "Fatima Al Mazrouei" });

    const chip = await screen.findByRole("button", { name: "Consent: Consent · all roles. Change or see the proof" });
    expect(screen.queryByRole("group", { name: "Consent" })).not.toBeInTheDocument();
    expect(screen.queryByText("Lawful basis")).not.toBeInTheDocument();

    await userEvent.click(chip);
    const popup = await screen.findByRole("dialog", { name: "Consent from Fatima Al Mazrouei" });
    expect(within(popup).getByRole("radio", { name: /Yes · all roles/ })).toHaveTextContent("now");
    await userEvent.click(within(popup).getByRole("button", { name: "Cancel" }));

    await userEvent.click(screen.getByRole("tab", { name: /^Positions/ }));
    expect(
      await screen.findByRole("button", { name: "Consent on Chief Financial Officer: Yes · all roles. Change or see the proof" }),
    ).toHaveTextContent("All roles");

    await userEvent.click(screen.getByRole("button", { name: "More for Fatima Al Mazrouei" }));
    expect(await screen.findByRole("menuitem", { name: /Send privacy notice/ })).toBeInTheDocument();
    expect(screen.getByRole("menuitem", { name: /Mark as notified/ })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /Ask for consent/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /Record an answer/ })).not.toBeInTheDocument();
  });

  it("draws no consent chip where the firm does not track consent", async () => {
    vi.mocked(candidatePrivacyApi.getCandidatePrivacy).mockResolvedValue({ ...TRACKING_FIRM, trackConsent: false });
    renderPage("/candidates?person=person-1");
    await screen.findByRole("heading", { name: "Fatima Al Mazrouei" });

    await waitFor(() => expect(candidatePrivacyApi.getCandidatePrivacy).toHaveBeenCalled());
    expect(screen.queryByRole("button", { name: /^Consent:/ })).not.toBeInTheDocument();
  });

  it("draws the position drawer's tabs, less what only a position holds, with tags and contacts in the header", async () => {
    vi.mocked(poolApi.getPerson).mockResolvedValue({
      ...record,
      contacts: { ...record.contacts, emails: [{ address: "fatima@example.com", kind: "work", verified: true, status: null, source: "manual", foundAt: "2026-09-01T00:00:00Z" }] },
    });
    renderPage("/candidates?person=person-1");

    expect(await screen.findByRole("heading", { name: "Fatima Al Mazrouei" })).toBeInTheDocument();
    expect(screen.getAllByRole("tab").map((tab) => tab.textContent?.replace(/\d+$/, ""))).toEqual([
      "Profile",
      "Notes",
      "Documents",
      "Activity",
      "Positions",
    ]);
    // Tags are the person's, on view whichever tab is open; so is the primary email.
    expect(await screen.findByRole("button", { name: "Remove tag Open to work" })).toBeInTheDocument();
    expect(screen.getByText("fatima@example.com")).toBeInTheDocument();
    // The package is a fold of Profile, closed until asked for.
    const profile = screen.getByRole("tabpanel");
    expect(within(profile).getByRole("button", { name: /^Summary/ })).toHaveAttribute("aria-expanded", "true");
    expect(within(profile).getByRole("button", { name: /^Compensation/ })).toHaveAttribute("aria-expanded", "false");

    await userEvent.click(screen.getByRole("tab", { name: /^Notes/ }));
    expect(await screen.findByLabelText("New note")).toBeInTheDocument();

    await userEvent.click(screen.getByRole("tab", { name: /^Positions/ }));
    expect(
      within(screen.getByRole("region", { name: "Positions" })).getByRole("button", { name: /Add to position/ }),
    ).toBeInTheDocument();
  });

  it("carries each workable position's next action on its card, and offers one where there is none", async () => {
    const workable = (candidateId: string, projectId: string, positionTitle: string) => ({
      ...record.positions[0],
      candidateId,
      projectId,
      positionTitle,
      workable: true,
    });
    vi.mocked(poolApi.getPerson).mockResolvedValue({
      ...record,
      positions: [workable("c1", "p1", "Chief Financial Officer"), workable("c2", "p2", "Group Treasurer")],
    });
    vi.mocked(tasksApi.getCandidateTasks).mockImplementation(async (projectId) => ({
      open:
        projectId === "p1"
          ? [
              {
                id: "t1",
                projectId: "p1",
                projectTitle: "Chief Financial Officer",
                candidateId: "c1",
                personId: "person-1",
                personName: "Fatima Al Mazrouei",
                title: "Call about the package",
                kind: "call",
                detail: null,
                presetId: null,
                note: null,
                assignee: { userId: "u1", fullName: "Alok Kumar", avatarUrl: null },
                createdBy: null,
                dueAt: null,
                status: "open",
                source: "manual",
                rule: null,
                completedAt: null,
                completedBy: null,
                createdAt: "2026-10-01T00:00:00Z",
                editable: true,
              },
            ]
          : [],
      done: [],
      doneCount: 0,
    }));
    renderPage("/candidates?person=person-1&tab=positions");

    const positions = await screen.findByRole("region", { name: "Positions" });
    expect(await within(positions).findByText("Call about the package")).toBeInTheDocument();
    expect(await within(positions).findByText("No next action here")).toBeInTheDocument();
    expect(within(positions).getByRole("button", { name: "Set next action" })).toBeInTheDocument();
  });

  it("keeps logged calls readable in their own group, whatever positions the person is on", async () => {
    vi.mocked(poolApi.getPoolNotes).mockResolvedValue([
      {
        id: "n-call",
        kind: "call",
        body: "Open to a move in Q2.",
        format: "plain",
        pinned: false,
        projectId: null,
        projectTitle: null,
        authorUserId: "u1",
        authorName: "Alok Kumar",
        authorAvatarUrl: null,
        createdAt: "2026-09-22T10:00:00Z",
        editedAt: null,
        editedByName: null,
        editable: true,
      },
    ]);
    renderPage("/candidates?person=person-1&tab=notes");

    const group = await screen.findByRole("region", { name: "Calls, meetings and messages" });
    expect(within(group).getByText("Open to a move in Q2.")).toBeInTheDocument();
  });

  it("deletes a note at once and takes it back with Undo", async () => {
    vi.mocked(poolApi.getPoolNotes).mockResolvedValue([
      {
        id: "n1",
        kind: "general",
        body: "Open to a move.",
        format: "plain",
        pinned: false,
        projectId: null,
        projectTitle: null,
        authorUserId: "u1",
        authorName: "Alok Kumar",
        authorAvatarUrl: null,
        createdAt: "2026-09-22T10:00:00Z",
        editedAt: null,
        editedByName: null,
        editable: true,
      },
    ]);
    vi.mocked(poolApi.removePoolNote).mockResolvedValue(undefined);
    vi.mocked(poolApi.restorePoolNote).mockResolvedValue({} as never);
    renderPage("/candidates?person=person-1&tab=notes");

    await userEvent.click(await screen.findByRole("button", { name: "Delete" }));
    await userEvent.click(await screen.findByRole("button", { name: "Delete note" }));
    await waitFor(() => expect(poolApi.removePoolNote).toHaveBeenCalledWith("person-1", "n1"));
    await userEvent.click(await screen.findByRole("button", { name: "Undo" }));

    await waitFor(() => expect(poolApi.restorePoolNote).toHaveBeenCalledWith("person-1", "n1"));
  });

  it("writes a note about the person rather than a position, unless one is picked", async () => {
    vi.mocked(poolApi.writePoolNote).mockResolvedValue({
      id: "n1",
      kind: "call",
      body: "Open to a move.",
      format: "plain",
      pinned: false,
      projectId: null,
      projectTitle: null,
      authorUserId: "u1",
      authorName: "Alok Kumar",
      authorAvatarUrl: null,
      createdAt: "2026-09-22T10:00:00Z",
      editedAt: null,
      editedByName: null,
      editable: true,
    });
    renderPage("/candidates?person=person-1&tab=records");

    await typeInto(await screen.findByRole("textbox", { name: "New note" }), "Open to a move.");
    await userEvent.click(screen.getByRole("button", { name: "Save note" }));
    await waitFor(() =>
      expect(poolApi.writePoolNote).toHaveBeenCalledWith("person-1", {
        kind: "general",
        body: "Open to a move.",
        format: "markdown",
        projectId: null,
      }),
    );

    await userEvent.selectOptions(screen.getByLabelText("Position this note is about"), "p1");
    await typeInto(screen.getByRole("textbox", { name: "New note" }), "Asked about the package.");
    await userEvent.click(screen.getByRole("button", { name: "Save note" }));
    await waitFor(() =>
      expect(poolApi.writePoolNote).toHaveBeenLastCalledWith(
        "person-1",
        expect.objectContaining({ projectId: "p1" }),
      ),
    );
  });

  it("sets the next action on the position the note was saved about, whatever the select says by then", async () => {
    let answer!: (note: PersonNote) => void;
    vi.mocked(poolApi.writePoolNote).mockImplementation(
      () =>
        new Promise((resolve) => {
          answer = resolve;
        }),
    );
    renderPage("/candidates?person=person-1&tab=records");

    await userEvent.selectOptions(await screen.findByLabelText("Position this note is about"), "p1");
    await userEvent.type(screen.getByLabelText("New note"), "Wants the package first.");
    await userEvent.click(screen.getByRole("button", { name: "Save & set next action" }));
    await userEvent.selectOptions(screen.getByLabelText("Position this note is about"), "");
    answer({
      id: "n1",
      kind: "call",
      body: "Wants the package first.",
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
    });

    expect(await screen.findByRole("dialog", { name: "Set next action" })).toBeInTheDocument();
    expect(screen.getByText("Linked to a call note · 03 Oct 2026")).toBeInTheDocument();
  });

  it("reads the activity feed with whom each line is about, and opens that person on their timeline", async () => {
    vi.mocked(poolApi.getActivityFeed).mockResolvedValue({
      entries: [{ ...fatima.lastActivity!, id: 3, kind: "TAGGED", details: { tagId: "t1", tag: "Open to work" } }],
      nextCursor: null,
    });
    renderPage("/candidates?view=activity");

    expect(await screen.findByText("tagged Fatima Al Mazrouei Open to work")).toBeInTheDocument();
    await userEvent.click(screen.getByText("tagged Fatima Al Mazrouei Open to work"));
    expect(await screen.findByRole("tab", { name: /Activity/, selected: true })).toBeInTheDocument();
  });

  it("opens a person as a step and moves between their tabs in place, so Back closes the drawer", async () => {
    renderPage();
    await userEvent.click((await screen.findAllByText("Fatima Al Mazrouei"))[0]);
    expect(await screen.findByRole("heading", { name: "Fatima Al Mazrouei" })).toBeInTheDocument();
    expect(screen.getByLabelText("Address")).toHaveTextContent("person=person-1");
    await userEvent.click(screen.getByRole("tab", { name: /^Notes/ }));
    expect(screen.getByLabelText("Address")).toHaveTextContent("tab=notes");

    await userEvent.click(screen.getByRole("button", { name: "Browser back" }));

    await waitFor(() => expect(screen.queryByRole("heading", { name: "Fatima Al Mazrouei" })).not.toBeInTheDocument());
    expect(screen.getByLabelText("Address")).toBeEmptyDOMElement();
  });

  it("keeps the page it was left on in the address, through the reset its filters run on arriving", async () => {
    vi.mocked(poolApi.listPool).mockResolvedValue({ ...page([fatima, rajesh]), totalCount: 120 });
    renderPage("/candidates?page=2");

    await screen.findAllByText("Fatima Al Mazrouei");
    await new Promise((settle) => setTimeout(settle, 0));
    expect(poolApi.listPool).toHaveBeenLastCalledWith(expect.anything(), 1, 50, expect.anything());
    expect(screen.getByLabelText("Address")).toHaveTextContent("page=2");
  });

  it("says the workspace has nobody yet rather than drawing an empty grid", async () => {
    vi.mocked(poolApi.listPool).mockResolvedValue({ ...page([]), poolSize: 0, totalCount: 0 });
    renderPage();

    expect(await screen.findByText("No candidates yet")).toBeInTheDocument();
  });
});
