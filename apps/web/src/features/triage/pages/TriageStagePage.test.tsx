import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Outlet, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "../../../components/ui/Toast";
import { AuthProvider } from "../../auth/AuthProvider";
import * as candidatesApi from "../../candidates/api/candidatesApi";
import * as poolApi from "../../candidates/api/poolApi";
import type { Candidate, CandidatesPage, PersonPosition, PersonRecord } from "../../candidates/api/types";
import * as customColumnsApi from "../../customcolumns/api/customColumnsApi";
import type { CustomColumn } from "../../customcolumns/api/types";
import * as positionApi from "../../position/api/positionApi";
import type { Compensation } from "../../position/api/types";
import * as projectsApi from "../../projects/api/projectsApi";
import type { Project } from "../../projects/api/types";
import * as companiesApi from "../../strategy/api/companiesApi";
import * as talentMapApi from "../../talentmap/api/talentMapApi";
import type { TalentMapPage } from "../../talentmap/api/types";
import type { CompanyResult, Facets } from "../../strategy/api/types";
import * as exportApi from "../api/exportApi";
import * as sourcingApi from "../../sourcing/api/sourcingApi";
import type { SavedCriteria, SourcingRun } from "../../sourcing/api/sourcingApi";
import * as triageApi from "../api/triageApi";
import type { StageLinesPage, TriageCompaniesPage, TriageCompany } from "../api/types";
import { stubFullscreenApi } from "../../../test/fullscreen";
import { pickStatus } from "../../../test/pickStatus";
import { TriageStagePage } from "./TriageStagePage";
import * as pipelineApi from "../../pipeline/api/pipelineApi";
import { aPipelinePage, aPipelineRow } from "../../../test/fixtures/pipelineRows";
import * as mailboxApi from "../../outreach/api/mailboxApi";
import type { Mailbox } from "../../outreach/api/mailboxApi";
import * as companyNotesApi from "../api/companyNotesApi";
import { typeInto } from "../../../test/noteEditor";
import { FOLLOWING_DATE_TIME } from "../../../test/fixtures/user";

vi.mock("../lib/triageStages", async (importOriginal) =>
  (await import("../../../test/shortlistAndDecline")).withShortlistAndDecline(await importOriginal()),
);

vi.mock("../../../lib/countries", () => import("../../../test/countries"));

vi.mock("../../auth/api/authApi");
vi.mock("../../candidates/api/candidatesApi", async (importOriginal) => ({
  // Keys are real; only the calls are mocked.
  ...(await importOriginal<typeof candidatesApi>()),
  getCandidates: vi.fn(),
  getCandidate: vi.fn(),
  createCandidate: vi.fn(),
  updateCandidate: vi.fn(),
  deleteCandidate: vi.fn(),
  changeCandidateStatus: vi.fn(),
  moveCandidateToStage: vi.fn(),
}));
vi.mock("../../candidates/api/poolApi", async (importOriginal) => ({
  ...(await importOriginal<typeof poolApi>()),
  getPerson: vi.fn(),
  addToPosition: vi.fn(),
}));
vi.mock("../../projects/api/projectsApi", async (importOriginal) => ({
  ...(await importOriginal<typeof projectsApi>()),
  projects: vi.fn(),
}));
vi.mock("../../customcolumns/api/customColumnsApi", async (importOriginal) => ({
  // Keys are real; only the calls are mocked.
  ...(await importOriginal<typeof customColumnsApi>()),
  getCustomColumns: vi.fn(),
  deleteCustomColumn: vi.fn(),
  defineCustomColumn: vi.fn(),
}));
vi.mock("../api/exportApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/exportApi")>()),
  saveCompaniesCsv: vi.fn(),
}));
vi.mock("../../position/api/positionApi", async (importOriginal) => ({
  // Keys are real; only the call is mocked.
  ...(await importOriginal<typeof positionApi>()),
  getBriefCompensation: vi.fn(),
}));
vi.mock("../../sourcing/api/sourcingApi", async (importOriginal) => ({
  // Keys and the in-progress predicate are real; only the calls are mocked.
  ...(await importOriginal<typeof sourcingApi>()),
  getSourcingConfig: vi.fn(),
  getLatestRun: vi.fn(),
  startSearch: vi.fn(),
  stopSearch: vi.fn(),
  getCriteria: vi.fn(),
  suggestCriteria: vi.fn(),
  saveCriteria: vi.fn(),
  countSearch: vi.fn(),
  getSuggestions: vi.fn(),
  addSuggested: vi.fn(),
}));
vi.mock("../api/importApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../api/importApi")>()),
  previewImport: vi.fn(),
  commitImport: vi.fn(),
}));
vi.mock("../api/triageApi", async (importOriginal) => ({
  // Keys are real; only the calls are mocked.
  ...(await importOriginal<typeof triageApi>()),
  getTriageCompanies: vi.fn(),
  getStageLines: vi.fn(),
  updateTriageCompany: vi.fn(),
  deleteTriageCompany: vi.fn(),
  countExecutivesAcross: vi.fn(),
  removeTriageCompanies: vi.fn(),
  moveTriageCompanies: vi.fn(),
  captureCompany: vi.fn(),
  addMarketCompany: vi.fn(),
  editTriageCompany: vi.fn(),
}));
vi.mock("../api/companyNotesApi", async (importOriginal) => ({
  ...(await importOriginal<typeof companyNotesApi>()),
  getCompanyNotes: vi.fn(),
  writeCompanyNote: vi.fn(),
}));
vi.mock("../../outreach/api/mailboxApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../outreach/api/mailboxApi")>()),
  getMailbox: vi.fn(),
}));
vi.mock("../../pipeline/api/pipelineApi", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../pipeline/api/pipelineApi")>()),
  getPipeline: vi.fn(),
}));
vi.mock("../../talentmap/api/talentMapApi", async (importOriginal) => ({
  // Keys are real; only the calls are mocked.
  ...(await importOriginal<typeof talentMapApi>()),
  getTalentMapConfig: vi.fn(),
  getTalentMap: vi.fn(),
  getTalentMapLocations: vi.fn(),
}));
// jsdom has no WebGL and mapbox-gl breaks at import; the globe is a stub drawing each pin as a button.
vi.mock("../../talentmap/components/TalentMapGlobe", () => ({
  default: ({
    features,
    onSelect,
  }: {
    features: { features: { id: string; properties: { label: string } }[] };
    onSelect: (id: string | null) => void;
  }) => (
    <div data-testid="globe-stub">
      {features.features.map((feature) => (
        <button key={feature.id} type="button" onClick={() => onSelect(feature.id)}>
          pin: {feature.properties.label}
        </button>
      ))}
    </div>
  ),
}));
vi.mock("../../strategy/api/companiesApi", async (importOriginal) => ({
  // The Add form reads the market: its picker searches the universe and its Sector and Country
  // fields offer the same vocabulary the Strategy filter is expressed in.
  ...(await importOriginal<typeof companiesApi>()),
  searchCompanies: vi.fn(),
  getCompany: vi.fn(),
  getFacets: vi.fn(),
}));
vi.mock("../../../lib/apiClient", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../lib/apiClient")>()),
  restoreSession: vi.fn(),
  setAccessToken: vi.fn(),
  // The page holds a live stream open. It stays silent unless a test speaks for it, so the grid
  // behaves exactly as it does between events and the fetch-mocked queries stay the only data source.
  streamEvents: vi.fn((_path: string, onEvent: (event: { name: string; data: string }) => void) => {
    streamListeners.push(onEvent);
    return new Promise<void>(() => {});
  }),
}));

const streamListeners: ((event: { name: string; data: string }) => void)[] = [];

const { ApiRequestError, restoreSession } = await import("../../../lib/apiClient");

const lead = {
  id: "u1",
  email: "alok@firm.example",
  fullName: "Alok Kumar",
  title: null,
  avatarUrl: null,
  avatarEditable: true,
  phone: null,
  linkedinUrl: null,
  emailVerified: true,
  hasPassword: true,
  timezone: "Asia/Dubai",
  dateTime: FOLLOWING_DATE_TIME,
  language: { effective: "en", own: null, workspace: "en" },
  platformActions: [],
  pendingInvitations: [],
  startPage: null,
  termsUpdateRequired: false,
  termsVersion: "2026-07-01",
  workspaces: [],
  workspace: {
    id: "w1",
    name: "Firm",
    slug: "firm",
    logoMark: "F",
    mode: "COMPANY" as const,
    emailDomain: "firm.example",
    joinedAt: null,
    company: null,
    roles: ["MEMBER" as const],
  },
};

/** A portal guest: seated CLIENT on this mandate, so WORK_VIEW and nothing else. */
const representative = {
  ...lead,
  id: "u9",
  fullName: "Dana Client",
  workspace: { ...lead.workspace, roles: ["CLIENT" as const] },
};

const project = {
  id: "p1",
  clientName: "Acme Corp",
  positionTitle: "CFO",
  team: [
    { memberId: "m1", userId: "u1", fullName: "Alok Kumar", avatarUrl: null,
      workspaceRoles: ["MEMBER"], projectRoles: ["LEAD"] },
    { memberId: "m9", userId: "u9", fullName: "Dana Client", avatarUrl: null,
      workspaceRoles: ["CLIENT"], projectRoles: ["CLIENT"] },
  ],
} as unknown as Project;

const acwa: TriageCompany = {
  id: "u1",
  apolloAccountId: "a1",
  source: "strategy",
  status: "inUniverse",
  noteCount: 0,
  noExecutiveFound: false,
  companyName: "ACWA Power",
  industry: "oil & energy",
  companyCountry: "Saudi Arabia",
  companyCity: "Riyadh",
  numEmployees: 3000,
  annualRevenue: null,
  website: null,
  companyLinkedinUrl: null,
  foundedYear: null,
  shortDescription: null,
  sourceUrl: null,
  logoUrl: null,
  customFields: {},
  addedAt: "2026-08-01T09:00:00Z",
};

const yasmin: Candidate = {
  id: "c1",
  triageCompanyId: "u1",
  companyName: "ACWA Power",
  fullName: "Yasmin El-Sayed",
  title: "VP Finance",
  seniority: "N-1",
  status: "engaged",
  linkedinUrl: null,
  locationCountry: null,
  locationCity: null,
  yearsExperience: null,
  aiInferredFields: [],
  summary: null,
  personId: "person-1",
  linkedinUrlLocked: false,
  compensation: {
    currency: null, baseSalary: null, bonus: null, allowances: null,
    longTermIncentive: null, noticePeriod: null, allowanceLines: [], longTermIncentiveTypes: [],
    expectations: null,
  },
  career: [],
  education: [],
  skills: [],
  languages: [],
  source: "manual",
  sourceUrl: null,
  customFields: {},
  addedAt: "2026-08-02T09:00:00Z",
  enrichedAt: null,
  contacts: { emails: [], phones: [], emailsLookedUpAt: null, phonesLookedUpAt: null, source: null },
};

const yasminOn = (positions: PersonPosition[]) =>
  ({
    personId: yasmin.personId,
    fullName: yasmin.fullName,
    positions,
    tagIds: [],
    doNotContact: null,
    processingRestriction: null,
  }) as unknown as PersonRecord;

const mappedOn = (position: Project): PersonPosition => ({
  candidateId: `c-${position.id}`,
  projectId: position.id,
  positionTitle: position.positionTitle,
  status: "identified",
  addedByUserId: "u1",
  addedByName: "Alok Kumar",
  addedAt: "2026-12-18T09:00:00Z",
  source: "manual",
  workable: true,
});

/** An executive whose employer is not in the mandate's universe. */
const unlistedExec: Candidate = {
  ...yasmin,
  id: "c9",
  triageCompanyId: null,
  companyName: "An Unlisted Holding",
  fullName: "Wei Ling Tan",
};

/** Two of each, so a filtered list can be shown to have left something out. */
const FACETS: Facets = {
  sectorGroups: [
    {
      name: "Energy & Resources",
      industries: [{ value: "oil & energy", label: "Oil & Energy", count: 240 }],
    },
    {
      name: "Industrials",
      industries: [{ value: "manufacturing", label: "Manufacturing", count: 610 }],
    },
  ],
  adjacentIndustries: {},
  marketSegments: [],
  employeeBands: [],
  revenueBands: [],
};

/** The market's own record of a company, as the picker reads it back once one is chosen. */
const marketAcwa = {
  apolloAccountId: "a7",
  companyName: "ACWA Power",
  industry: "oil & energy",
  companyCountry: "Saudi Arabia",
  companyCity: "Riyadh",
  numEmployees: 3000,
  annualRevenue: 6_000_000_000,
  website: "https://acwapower.example",
  logoUrl: null,
  shortDescription: "Develops and operates power and desalination plants.",
  foundedYear: 2004,
  companyLinkedinUrl: null,
  keywords: [],
  technologies: [],
  sicCodes: [],
  naicsCodes: [],
} as unknown as CompanyResult;

/** A column this mandate added to its own grid — the thing an import defines when a header is new. */
const ethnicity: CustomColumn = {
  id: "cc1",
  target: "candidate",
  fieldKey: "ethnicity",
  label: "Ethnicity",
  dataType: "text",
  displayOrder: 0,
  hidden: false,
};

const peopleOf = (candidates: Candidate[]): CandidatesPage => ({
  candidates,
  totalCount: candidates.length,
  page: 0,
  size: 25,
});

/**
 * The server's pairing, standing in for `getStageLines` so the fixtures keep describing a stage's companies
 * (`getTriageCompanies`) and the people at them (`getCandidates`) apart: a company with nobody listed keeps a line,
 * the executives at no company of the mandate close the last page, and the executive filters narrow per person.
 */
async function linesFromFixtures(
  projectId: string,
  scope: triageApi.StageLinesQuery,
  signal?: AbortSignal,
): Promise<StageLinesPage> {
  const companies = await triageApi.getTriageCompanies(projectId, scope.status, scope.page, scope.size, scope.query,
    scope.executiveQuery, scope.executiveStatuses, scope.search, scope.sort, signal);
  const ids = companies.companies.map((company) => company.id);
  const peopleScope = { query: scope.executiveQuery, search: scope.search, triageStatus: scope.status };
  const mapped = ids.length > 0
    ? await candidatesApi.getCandidates(projectId, { triageCompanyIds: ids, ...peopleScope }, signal)
    : undefined;
  const lastPage = Math.max(0, Math.ceil(companies.totalCount / scope.size) - 1);
  const unmapped = !scope.query.trim() && scope.page === lastPage
    ? await candidatesApi.getCandidates(projectId, { unmapped: true, ...peopleScope }, signal)
    : undefined;
  const matches = (candidate: Candidate) =>
    (scope.executiveStatuses.length === 0 || scope.executiveStatuses.includes(candidate.status)) &&
    candidate.fullName.toLowerCase().includes(scope.executiveQuery.toLowerCase());
  const people = (mapped?.candidates ?? []).filter(matches);
  const lines = companies.companies.flatMap<StageLinesPage["lines"][number]>((company) => {
    const at = people.filter((candidate) => candidate.triageCompanyId === company.id);
    return at.length === 0 ? [{ company, candidate: null }] : at.map((candidate) => ({ company, candidate }));
  });
  const atNoCompany = (unmapped?.candidates ?? []).filter((candidate) => candidate.triageCompanyId == null);
  for (const candidate of atNoCompany.filter(matches)) lines.push({ company: null, candidate });
  return {
    lines,
    addedBy: { ...(mapped?.addedBy ?? {}), ...(unmapped?.addedBy ?? {}) },
    totalCount: companies.totalCount,
    page: scope.page,
    size: scope.size,
    counts: companies.counts,
    truncated: false,
  };
}

const companyNote = (body: string): companyNotesApi.CompanyNote => ({
  id: "cn1",
  kind: "general",
  body,
  format: "plain",
  pinned: false,
  authorUserId: "u-lead",
  authorName: "Yara Haddad",
  authorAvatarUrl: null,
  createdAt: "2026-10-03T08:00:00Z",
  editedAt: null,
  editedByName: null,
  editable: true,
});

const pageOf = (overrides: Partial<TriageCompaniesPage> = {}): TriageCompaniesPage => ({
  companies: [acwa],
  totalCount: 1,
  page: 0,
  size: 25,
  counts: { inUniverse: 1, shortlisted: 0, declined: 0 },
  ...overrides,
});

const mapPageOf = (): TalentMapPage => ({
  companies: [acwa],
  totalCompanies: 1,
  candidates: [yasmin],
  totalCandidates: 1,
  locations: { u1: { latitude: 24.7, longitude: 46.7, precision: "CITY", placeLabel: "Riyadh, Saudi Arabia", country: "Saudi Arabia", countryCode: "SA" } },
  geocodingPending: 0,
});

/** Only the currency is read off it: the brief states what this mandate's packages are quoted in. */
const BRIEF_PACKAGE = {
  currency: "SAR",
  salaryMin: null,
  salaryMax: null,
  baseSalaryMode: "ANNUAL",
  bonusValue: null,
  bonusBasis: null,
  incentiveType: null,
  incentiveAmount: null,
  incentiveVesting: null,
  benefits: [],
} as Compensation;

/** The address the page is on, and the browser's Back, for the tests of what opening and closing leave in history. */
function AddressProbe() {
  const navigate = useNavigate();
  return (
    <>
      <output aria-label="Address">{useLocation().search}</output>
      <button type="button" onClick={() => navigate(-1)}>
        Browser back
      </button>
    </>
  );
}

/** The page reads the project from ProjectLayout's outlet — a bare shell stands in for the layout. */
const stageTree = (slug: string, proj: Project, search = "", withAddress = false) => (
  <MemoryRouter initialEntries={[`/projects/${proj.id}/companies/${slug}${search}`]}>
    {withAddress && <AddressProbe />}
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AuthProvider>
        <ToastProvider>
          <Routes>
            <Route element={<Outlet context={{ project: proj }} />}>
              <Route path="/projects/:projectId/companies/:stage" element={<TriageStagePage />} />
            </Route>
          </Routes>
        </ToastProvider>
      </AuthProvider>
    </QueryClientProvider>
  </MemoryRouter>
);

const renderStage = (slug = "universe", proj: Project = project) => render(stageTree(slug, proj));

/** The rarer settings and data actions are under Advanced ▾. */
const openAdvanced = async () => userEvent.click(await screen.findByRole("button", { name: /^Advanced/ }));

/** Add executive and Add company are under Create ▾. */
const openCreate = async () => userEvent.click(await screen.findByRole("button", { name: /^Create/ }));

/** The strip is the nearest `role="status"` box around one of its lines. */

const NO_OUTREACH: Mailbox = { offered: false, providers: [], bookingLinkOffered: false, connection: null };

const CONNECTED_MAILBOX: Mailbox = {
  offered: true,
  providers: ["google"],
  bookingLinkOffered: false,
  connection: {
    address: "alok@firm.example",
    provider: "google",
    status: "ACTIVE",
    dailyCap: 50,
    timeZone: "Asia/Dubai",
    connectedAt: "2026-10-01T09:00:00Z",
    movesOffNylas: false,
    runsStoppedByMove: 0,
    liveSequences: 0,
    livePeople: 0,
    readsReplies: true,
    reconnectToReadReplies: false,
    sentToday: 0,
    scheduledEmails: 0,
  },
};

const SOURCING_OFF = {
  enabled: false,
  maxCompaniesPerRun: 10,
  perCompanyChoices: [3, 5, 10],
  defaultPerCompany: 3,
  lostAfterSeconds: 240,
  parallelism: 4,
};

const DRAFTED: SavedCriteria = {
  criteria: {
    levels: ["C_LEVEL", "SENIOR_VP", "VP_HEAD_DIRECTOR"],
    functionTerms: ["Finance", "Financial"],
    standaloneTitles: ["CFO"],
    localLevelWords: [],
    excludedWords: ["Assistant"],
    suggestions: ["Treasury"],
    roleSummary: null,
    countryCodes: ["AE"],
    perCompany: 3,
  },
  source: "AI",
  briefChanged: false,
  updatedAt: "2026-11-03T10:00:00Z",
};

const runOf = (overrides: Partial<SourcingRun> = {}): SourcingRun => ({
  id: "run1",
  status: "RUNNING",
  companies: [
    { triageCompanyId: "u1", companyName: "ACWA Power", searchable: true },
    { triageCompanyId: "u2", companyName: "Hand Typed Co", searchable: false },
  ],
  companiesTotal: 2,
  companiesDone: 0,
  suggested: 0,
  profilesBought: 0,
  profilesCached: 0,
  stopRequested: false,
  searched: null,
  outcomes: [],
  // Now, not a fixed date: a run marked running for more than a few minutes reads as lost.
  requestedAt: new Date().toISOString(),
  startedAt: new Date().toISOString(),
  finishedAt: null,
  error: null,
  ...overrides,
});

/**
 * The Companies section: two stages of a mandate's triaged universe, each its own page, rendered in
 * the same grid Strategy uses — plus the three writes the section added (move, remove, capture).
 */
describe("TriageStagePage", () => {
  beforeEach(async () => {
    // resetAllMocks strips implementations set in the mock factory, so they are set here or not at all.
    vi.resetAllMocks();
    vi.mocked(restoreSession).mockResolvedValue("token");
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(lead);
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf());
    vi.mocked(triageApi.getStageLines).mockImplementation(linesFromFixtures);
    vi.mocked(candidatesApi.getCandidates).mockResolvedValue(peopleOf([]));
    vi.mocked(poolApi.getPerson).mockRejectedValue(
      new ApiRequestError({ code: "FORBIDDEN", detail: "Forbidden", status: 403, correlationId: "x" }),
    );
    vi.mocked(companiesApi.getFacets).mockResolvedValue(FACETS);
    vi.mocked(companiesApi.searchCompanies).mockResolvedValue({ companies: [] });
    vi.mocked(companiesApi.getCompany).mockResolvedValue(marketAcwa);
    vi.mocked(customColumnsApi.getCustomColumns).mockResolvedValue({ columns: [] });
    vi.mocked(exportApi.saveCompaniesCsv).mockResolvedValue(undefined);
    vi.mocked(positionApi.getBriefCompensation).mockResolvedValue(BRIEF_PACKAGE);
    vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue({ enabled: false, publicToken: null });
    vi.mocked(talentMapApi.getTalentMap).mockResolvedValue(mapPageOf());
    vi.mocked(pipelineApi.getPipeline).mockResolvedValue(aPipelinePage([]));
    vi.mocked(mailboxApi.getMailbox).mockResolvedValue(NO_OUTREACH);
    // Off unless a test turns it on: most of this suite is about the grid, not Find executives.
    vi.mocked(sourcingApi.getSourcingConfig).mockResolvedValue(SOURCING_OFF);
    vi.mocked(sourcingApi.getLatestRun).mockResolvedValue(null);
    vi.mocked(sourcingApi.getCriteria).mockResolvedValue(null);
    vi.mocked(sourcingApi.suggestCriteria).mockResolvedValue(DRAFTED);
    vi.mocked(sourcingApi.getSuggestions).mockResolvedValue({ companies: [] });
    vi.mocked(sourcingApi.countSearch).mockResolvedValue({
      counted: true,
      companies: [{ triageCompanyId: "u1", companyName: "ACWA Power", searchable: true, match: 4, onFile: 1, toBuy: 3 }],
      levels: [],
      words: [{ word: "Treasury", count: 2 }],
      match: 4,
      onFile: 1,
      toBuy: 3,
    });
    streamListeners.length = 0;
    localStorage.clear();
    sessionStorage.clear();
  });

  it("opens the add form a phone's quick action asked for, once", async () => {
    render(stageTree("universe", project, "?add=company"));

    expect(await screen.findByRole("dialog", { name: /Add a company/i })).toBeInTheDocument();
  });

  it("opens a blank executive for a phone's Add executive", async () => {
    render(stageTree("universe", project, "?add=executive"));

    expect(await screen.findByRole("dialog", { name: /Add executive/i })).toBeInTheDocument();
  });

  it("opens the import a link from outside Uncava asked for", async () => {
    render(stageTree("universe", project, "?import=1"));

    expect(await screen.findByRole("dialog", { name: /Import companies and people/i })).toBeInTheDocument();
  });

  describe("Find executives", () => {
    const offered = () =>
      vi.mocked(sourcingApi.getSourcingConfig).mockResolvedValue({ ...SOURCING_OFF, enabled: true });

    it("is not drawn until the deployment says it offers the search, and never for a client seat", async () => {
      renderStage();
      await screen.findByText("ACWA Power");
      await waitFor(() => expect(sourcingApi.getSourcingConfig).toHaveBeenCalled());
      expect(screen.queryByRole("button", { name: /Find executives/i })).not.toBeInTheDocument();
    });

    it("opens the panel on the ticked companies, drafts the search on its first open, and searches them at once", async () => {
      offered();
      vi.mocked(sourcingApi.startSearch).mockResolvedValue(runOf({ status: "QUEUED" }));
      renderStage();

      const find = await screen.findByRole("button", { name: /^Find executives/ });
      expect(find).toHaveAttribute("aria-disabled", "true");
      await userEvent.click(find);
      expect(await screen.findByText("Tick up to 10 companies to find executives there")).toBeInTheDocument();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));
      expect(find).not.toHaveAttribute("aria-disabled");
      expect(find).toHaveTextContent("Find executives· 1");
      await userEvent.click(find);

      const panel = await screen.findByRole("dialog", { name: "Find executives" });
      await waitFor(() => expect(sourcingApi.suggestCriteria).toHaveBeenCalledWith("p1", ["u1"]));
      await waitFor(() => expect(sourcingApi.countSearch).toHaveBeenCalled());
      await waitFor(() => expect(sourcingApi.startSearch).toHaveBeenCalledWith("p1", ["u1"]));
      expect(sourcingApi.startSearch).toHaveBeenCalledTimes(1);
      expect(panel).toBeInTheDocument();
    });

    it("counts the companies the ticked rows name, and says so past the cap", async () => {
      vi.mocked(sourcingApi.getSourcingConfig).mockResolvedValue({
        ...SOURCING_OFF,
        enabled: true,
        maxCompaniesPerRun: 1,
      });
      const other: TriageCompany = { ...acwa, id: "u2", companyName: "Almarai" };
      vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
        pageOf({ companies: [acwa, other], counts: { inUniverse: 2, shortlisted: 0, declined: 0 } }),
      );
      vi.mocked(candidatesApi.getCandidates).mockResolvedValue(peopleOf([yasmin, { ...yasmin, id: "c2", fullName: "Omar Saleh" }]));
      renderStage();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select Yasmin El-Sayed at ACWA Power" }));
      await userEvent.click(screen.getByRole("checkbox", { name: "Select Omar Saleh at ACWA Power" }));
      const find = screen.getByRole("button", { name: /^Find executives/ });
      expect(find).toHaveTextContent("Find executives· 1");
      expect(find).not.toHaveAttribute("aria-disabled");

      await userEvent.click(screen.getByRole("checkbox", { name: "Select Almarai" }));
      expect(find).toHaveTextContent("Find executives· 2");
      expect(find).toHaveAttribute("title", "Find executives works on 1 company at most — 2 are ticked");
      await userEvent.click(find);
      expect(await screen.findByText("Find executives works on 1 company at most — 2 are ticked")).toBeInTheDocument();
      expect(screen.queryByRole("dialog", { name: "Find executives" })).not.toBeInTheDocument();
    });

    it("asks at an empty slot whether to find with Uncava or add by hand", async () => {
      offered();
      renderStage();

      await screen.findByRole("button", { name: /^Find executives/ });
      await userEvent.click(screen.getByRole("button", { name: /Add an executive at ACWA Power/i }));
      await userEvent.click(screen.getByRole("menuitem", { name: /Find with Uncava/ }));
      expect(await screen.findByRole("dialog", { name: "Find executives" })).toBeInTheDocument();
      await waitFor(() => expect(sourcingApi.countSearch).toHaveBeenCalledWith("p1", ["u1"], expect.anything(), expect.anything()));

      await userEvent.click(screen.getByRole("button", { name: "Close" }));
      await userEvent.click(screen.getByRole("button", { name: /Add an executive at ACWA Power/i }));
      await userEvent.click(screen.getByRole("menuitem", { name: /Add manually/ }));
      expect(await screen.findByRole("dialog", { name: /Add executive/i })).toBeInTheDocument();
    });

    it("opens the last search from the button's menu whatever is ticked", async () => {
      offered();
      vi.mocked(sourcingApi.getLatestRun).mockResolvedValue(runOf({ status: "COMPLETED", companiesDone: 2, suggested: 3 }));
      localStorage.setItem("lightmove.sourcing.opened.p1", runOf().id);
      renderStage();

      await userEvent.click(await screen.findByRole("button", { name: "Find executives options" }));
      await userEvent.click(screen.getByRole("menuitem", { name: /Open the last search/ }));
      expect(await screen.findByRole("dialog", { name: "Find executives" })).toBeInTheDocument();
    });

    it("carries the search on the toolbar button: still a button while it runs, then a count of who fits", async () => {
      offered();
      vi.mocked(sourcingApi.getLatestRun).mockResolvedValue(runOf({ id: "run3", status: "RUNNING", companiesDone: 1 }));
      renderStage();

      const running = await screen.findByRole("button", { name: /Finding… 1\/2/i });
      expect(running).not.toHaveAttribute("aria-disabled");

      vi.mocked(sourcingApi.getLatestRun).mockResolvedValue(
        runOf({ id: "run3", status: "COMPLETED", companiesDone: 2, suggested: 7 }),
      );
      act(() => {
        for (const listener of streamListeners) listener({ name: "change", data: '{"kind":"executive-sourcing"}' });
      });

      expect(await screen.findByRole("button", { name: /Find executives\s*7/i })).toBeInTheDocument();
      expect(await screen.findByText(/7 executives found at 2 companies/i)).toBeInTheDocument();

      await userEvent.click(screen.getByRole("button", { name: /Find executives\s*7/i }));
      await screen.findByRole("dialog", { name: "Find executives" });
      expect(screen.queryByRole("button", { name: /Find executives\s*7/i })).not.toBeInTheDocument();
    });
  });

  it("reads the stage from the URL and asks the API for that status", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
      pageOf({ companies: [{ ...acwa, status: "shortlisted" }], counts: { inUniverse: 0, shortlisted: 1, declined: 0 } }),
    );
    renderStage("shortlisted");

    expect(await screen.findByText("ACWA Power")).toBeInTheDocument();
    expect(vi.mocked(triageApi.getTriageCompanies).mock.calls[0][1]).toBe("shortlisted");
  });

  it("the Status column's checkbox filter offers only the statuses on the grid, and ticks into the server read", async () => {
    // Yasmin is Engaged; a second mapped exec is Interested — the closed vocabulary has seven values,
    // only two of which this mandate's own people actually carry.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin, { ...yasmin, id: "c2", status: "interested" }]),
    );
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });

    await userEvent.click(within(grid).getByRole("button", { name: "Status column menu" }));
    expect(screen.queryByRole("textbox", { name: "Filter by status" })).not.toBeInTheDocument();
    expect(await screen.findByRole("checkbox", { name: "Interested" })).not.toBeChecked();
    expect(screen.getByRole("checkbox", { name: "Engaged" })).not.toBeChecked();
    // Identified is in the vocabulary but not on this grid, so it gets no checkbox to sit unusable.
    expect(screen.queryByRole("checkbox", { name: "Identified" })).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole("checkbox", { name: "Interested" }));

    await waitFor(() =>
      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[6]).toEqual(["interested"]),
    );
    // Still open: a tick narrows the read without closing the menu the way Apply does for text.
    expect(screen.getByRole("checkbox", { name: "Interested" })).toBeChecked();
  });

  it("ticking a status hides a kept company's other executives, not just the ones with no match at all", async () => {
    // The server's own filter is company-level (EXISTS: does ACWA have *a* Contacted executive), so
    // the company stays on the page for Omar alone — the grid must not then also draw Yasmin's row
    // just because she happens to work there too.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(
        scope.unmapped
          ? []
          : [yasmin, { ...yasmin, id: "c2", fullName: "Omar Haddad", status: "contacted" }],
      ),
    );
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    expect(await screen.findByText("Yasmin El-Sayed")).toBeInTheDocument();
    expect(screen.getByText("Omar Haddad")).toBeInTheDocument();

    await userEvent.click(within(grid).getByRole("button", { name: "Status column menu" }));
    await userEvent.click(screen.getByRole("checkbox", { name: "Contacted" }));

    await waitFor(() => expect(screen.queryByText("Yasmin El-Sayed")).not.toBeInTheDocument());
    expect(screen.getByText("Omar Haddad")).toBeInTheDocument();
    // Omar's row is the company's only remaining line, not a second one alongside Yasmin's.
    expect(screen.getAllByText("ACWA Power")).toHaveLength(1);
  });

  it("typing an executive's name hides a kept company's other executives, not just the ones with no match at all", async () => {
    // Same shape as the Status case above: the server's Executive-name filter is also company-level
    // (EXISTS: does ACWA have *an* executive named "Alok"), so the company stays on the page for Alok
    // alone — the grid must not then also draw Ambrish's row just because he happens to work there too.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(
        scope.unmapped
          ? []
          : [yasmin, { ...yasmin, id: "c2", fullName: "Ambrish Rao" }, { ...yasmin, id: "c3", fullName: "Alok Kumar" }],
      ),
    );
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    expect(await screen.findByText("Yasmin El-Sayed")).toBeInTheDocument();
    expect(screen.getByText("Ambrish Rao")).toBeInTheDocument();
    expect(screen.getByText("Alok Kumar")).toBeInTheDocument();

    await userEvent.click(within(grid).getByRole("button", { name: "Executive column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by executive name" }), "Alok");

    await waitFor(() => expect(screen.queryByText("Yasmin El-Sayed")).not.toBeInTheDocument());
    expect(screen.queryByText("Ambrish Rao")).not.toBeInTheDocument();
    expect(screen.getByText("Alok Kumar")).toBeInTheDocument();
    // Alok's row is the company's only remaining line, not one of three alongside the others.
    expect(screen.getAllByText("ACWA Power")).toHaveLength(1);
  });

  it("clears the executive filter from the ✕ in its box, and every column filter from the toolbar's Filter button", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin, { ...yasmin, id: "c3", fullName: "Alok Kumar" }]),
    );
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findByText("Yasmin El-Sayed");
    expect(screen.queryByRole("button", { name: "Clear all filters" })).not.toBeInTheDocument();

    await userEvent.click(within(grid).getByRole("button", { name: "Executive column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by executive name" }), "Alok");
    await waitFor(() => expect(screen.queryByText("Yasmin El-Sayed")).not.toBeInTheDocument());

    await userEvent.click(screen.getByRole("button", { name: "Clear filter" }));
    expect(screen.getByRole("textbox", { name: "Filter by executive name" })).toHaveValue("");
    await waitFor(() => expect(screen.getByText("Yasmin El-Sayed")).toBeInTheDocument());

    await userEvent.type(screen.getByRole("textbox", { name: "Filter by executive name" }), "Alok");
    await waitFor(() => expect(screen.queryByText("Yasmin El-Sayed")).not.toBeInTheDocument());
    expect(screen.getByRole("button", { name: "Filter, 1 applied" })).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Clear all filters" }));

    await waitFor(() => expect(screen.getByText("Yasmin El-Sayed")).toBeInTheDocument());
    expect(screen.queryByRole("button", { name: "Clear all filters" })).not.toBeInTheDocument();
  });

  it("adds a Status filter from the toolbar's Filter panel, and the button then counts it", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin, { ...yasmin, id: "c2", status: "interested" }]),
    );
    renderStage();
    await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findAllByText("Yasmin El-Sayed");

    await userEvent.click(screen.getByRole("button", { name: "Filter" }));
    await userEvent.click(screen.getByRole("button", { name: "Add filter" }));
    await userEvent.click(
      within(screen.getByRole("group", { name: "Choose a column to filter" })).getByRole("button", { name: "Status" }),
    );
    await userEvent.click(await screen.findByRole("checkbox", { name: "Interested" }));

    await waitFor(() =>
      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[6]).toEqual(["interested"]),
    );
    expect(screen.getByRole("button", { name: "Filter, 1 applied" })).toBeInTheDocument();
    expect(screen.getByRole("checkbox", { name: "Interested" })).toBeChecked();
  });

  it("offers no Status checkbox at all when the grid holds at most one status", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findByText("Yasmin El-Sayed");

    await userEvent.click(within(grid).getByRole("button", { name: "Status column menu" }));
    expect(screen.queryByText("Filter by")).not.toBeInTheDocument();
    // The grid's own tick boxes aside: the menu offers none.
    expect(screen.queryAllByRole("checkbox").filter((box) => !grid.contains(box))).toHaveLength(0);
  });

  it("forgets the previous mandate's Status options on a project switch, even without a stage change", async () => {
    // The outlet's `project` can change without the :stage URL segment changing — a project switcher
    // used while sitting on the same tab. seenExecutiveStatuses is local state; only remounting the
    // page (keyed on project id, not just stage) can drop the previous mandate's leftover options.
    // Two statuses per project: the filter withholds its checkboxes entirely below that (see the
    // "at most one status" case above), so one alone couldn't tell a leftover option from a missing one.
    const project2: Project = { ...project, id: "p2" };
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (projectId, scope) => {
      if (scope.unmapped) return peopleOf([]);
      return peopleOf(
        projectId === "p2"
          ? [{ ...yasmin, id: "c3", status: "identified" }, { ...yasmin, id: "c4", status: "contacted" }]
          : [yasmin, { ...yasmin, id: "c2", status: "interested" }],
      );
    });

    const { rerender } = renderStage("universe", project);
    let grid = await screen.findByRole("table", { name: /In universe companies/i });
    await userEvent.click(within(grid).getByRole("button", { name: "Status column menu" }));
    expect(await screen.findByRole("checkbox", { name: "Engaged" })).toBeInTheDocument();
    await userEvent.keyboard("{Escape}");

    rerender(stageTree("universe", project2));
    grid = await screen.findByRole("table", { name: /In universe companies/i });
    await userEvent.click(within(grid).getByRole("button", { name: "Status column menu" }));
    expect(await screen.findByRole("checkbox", { name: "Identified" })).toBeInTheDocument();
    expect(screen.queryByRole("checkbox", { name: "Engaged" })).not.toBeInTheDocument();
    expect(screen.queryByRole("checkbox", { name: "Interested" })).not.toBeInTheDocument();
  });

  it("renders the companies in the shared grid", async () => {
    renderStage();

    // The same role structure Strategy's table produces — that is the point of the shared DataGrid.
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    expect(within(grid).getByText("ACWA Power")).toBeInTheDocument();
    expect(within(grid).getByText("Saudi Arabia")).toBeInTheDocument();
    // Source is off by default: it is provenance for a reader questioning a figure, not a column to
    // carry on every scan. The Columns picker still has it, and the panel always shows it.
    expect(within(grid).queryByText("Strategy")).not.toBeInTheDocument();
    expect(within(grid).queryByRole("columnheader", { name: /Source/i })).not.toBeInTheDocument();
  });

  it("moves a company through the existing PATCH rather than a stage-specific endpoint", async () => {
    vi.mocked(triageApi.updateTriageCompany).mockResolvedValue({ ...acwa, status: "shortlisted" });
    renderStage();

    await screen.findByText("ACWA Power");
    await userEvent.click(screen.getByRole("button", { name: /Shortlist: ACWA Power/i }));

    await waitFor(() =>
      expect(triageApi.updateTriageCompany).toHaveBeenCalledWith("p1", "u1", {
        status: "shortlisted",
        executiveIds: [],
      }),
    );
  });

  it("undoes a move by sending the company back with exactly the people it carried", async () => {
    vi.mocked(triageApi.updateTriageCompany).mockResolvedValue({ ...acwa, status: "shortlisted" });
    // The grid's read names a query; the move's own read of who stands with the company does not.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.query === undefined && !scope.unmapped ? [{ ...yasmin, triageStatus: "inUniverse" }] : []),
    );
    renderStage();

    await screen.findByText("ACWA Power");
    await userEvent.click(screen.getByRole("button", { name: /Shortlist: ACWA Power/i }));
    await waitFor(() =>
      expect(candidatesApi.getCandidates).toHaveBeenCalledWith("p1", {
        triageCompanyIds: ["u1"],
        triageStatus: "inUniverse",
      }),
    );
    expect(await screen.findByText("ACWA Power and 1 executive moved to the shortlist")).toBeInTheDocument();
    expect(triageApi.updateTriageCompany).toHaveBeenCalledWith("p1", "u1", {
      status: "shortlisted",
      executiveIds: ["c1"],
    });
    await userEvent.click(await screen.findByRole("button", { name: "Undo" }));

    await waitFor(() =>
      expect(triageApi.updateTriageCompany).toHaveBeenLastCalledWith("p1", "u1", {
        status: "inUniverse",
        executiveIds: ["c1"],
      }),
    );
    expect(await screen.findByText("ACWA Power and 1 executive moved to the universe")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Undo" })).not.toBeInTheDocument();
  });

  it("only offers the moves a company has not already made", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
      pageOf({ companies: [{ ...acwa, status: "declined" }] }),
    );
    renderStage("declined");

    await screen.findByText("ACWA Power");
    // Every button on a row should do something: a declined company is not offered Decline.
    expect(screen.queryByRole("button", { name: /^Decline: ACWA Power/i })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Back to universe: ACWA Power/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Shortlist: ACWA Power/i })).toBeInTheDocument();
  });

  it("marks a company as no executive found from the add form, closing it unsaved", async () => {
    vi.mocked(triageApi.updateTriageCompany).mockResolvedValue({ ...acwa, noExecutiveFound: true });
    renderStage();

    await screen.findByText("ACWA Power");
    await userEvent.click(screen.getByRole("button", { name: /Add an executive at ACWA Power/i }));
    const form = await screen.findByRole("dialog", { name: /Add executive/i });
    await userEvent.click(within(form).getByRole("button", { name: /^No executive found$/i }));

    await waitFor(() =>
      expect(triageApi.updateTriageCompany).toHaveBeenCalledWith("p1", "u1", {
        noExecutiveFound: true,
      }),
    );
    // The research concluded: the form closes on the flag rather than on a saved profile.
    expect(screen.queryByRole("dialog", { name: /Add executive/i })).not.toBeInTheDocument();
  });

  it("offers no flag to a form opened without a company, whose row there is nothing to flag", async () => {
    renderStage();

    await screen.findByText("ACWA Power");
    await openCreate();
    await userEvent.click(screen.getByRole("menuitem", { name: "Add executive" }));

    const form = await screen.findByRole("dialog", { name: /Add executive/i });
    expect(within(form).queryByRole("button", { name: /^No executive found$/i })).not.toBeInTheDocument();
  });

  it("shows a flagged company's muted icon instead of the empty slot, still opening the add form", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
      pageOf({ companies: [{ ...acwa, noExecutiveFound: true }] }),
    );
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue({ ...yasmin, id: "c3" });
    renderStage();

    await screen.findByText("ACWA Power");
    expect(screen.queryByRole("button", { name: /Add an executive at ACWA Power/i })).not.toBeInTheDocument();

    await userEvent.click(
      screen.getByRole("button", { name: /No executive found at ACWA Power/i }),
    );
    expect(await screen.findByRole("dialog", { name: /Add executive/i })).toBeInTheDocument();
  });

  it("opens the company's Notes tab from the grid's notes chip", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ companies: [{ ...acwa, noteCount: 2 }] }));
    vi.mocked(companyNotesApi.getCompanyNotes).mockResolvedValue([companyNote("Their CFO is moving to Riyadh")]);
    renderStage();

    await screen.findByText("ACWA Power");
    const grid = screen.getByRole("table", { name: /In universe companies/i });
    await userEvent.click(within(grid).getByRole("button", { name: "2 notes on ACWA Power" }));

    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    expect(within(panel).getByRole("tab", { name: /Notes/ })).toHaveAttribute("aria-selected", "true");
    expect(await within(panel).findByText("Their CFO is moving to Riyadh")).toBeInTheDocument();
  });

  it("changes a candidate's status inline from the grid's own Status column", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    vi.mocked(candidatesApi.changeCandidateStatus).mockResolvedValue({
      ...yasmin,
      status: "interested",
    });
    renderStage();

    await screen.findByText("Yasmin El-Sayed");
    await pickStatus(/^Status for Yasmin El-Sayed:/, "Interested");

    await waitFor(() =>
      expect(candidatesApi.changeCandidateStatus).toHaveBeenCalledWith("p1", "c1", "interested", null),
    );
  });

  it("keeps one row's busy state independent of another's, so a second row's write cannot re-enable it early", async () => {
    const gulf = { ...acwa, id: "u2", apolloAccountId: "a2", companyName: "Gulf Industrial" };
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
      pageOf({ companies: [acwa, gulf], totalCount: 2, counts: { inUniverse: 2, shortlisted: 0, declined: 0 } }),
    );
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [{ ...yasmin, triageCompanyId: "u2", companyName: "Gulf Industrial" }]),
    );
    // ACWA's own mutation is left hanging, so it is still in flight when Gulf's row writes and settles.
    let resolveMarkNoExecutiveFound: ((value: TriageCompany) => void) | undefined;
    vi.mocked(triageApi.updateTriageCompany).mockImplementation(
      () => new Promise((resolve) => { resolveMarkNoExecutiveFound = resolve; }),
    );
    vi.mocked(candidatesApi.changeCandidateStatus).mockResolvedValue({ ...yasmin, status: "interested" });
    renderStage();

    await screen.findByText("ACWA Power");
    await screen.findByText("Yasmin El-Sayed");
    // ACWA's flag write starts from its add form and holds the company's id busy, which the grid
    // shows as ACWA's own row actions staying disabled.
    await userEvent.click(screen.getByRole("button", { name: /Add an executive at ACWA Power/i }));
    const form = await screen.findByRole("dialog", { name: /Add executive/i });
    await userEvent.click(within(form).getByRole("button", { name: /^No executive found$/i }));
    const acwaMoveButton = screen.getByRole("button", { name: /Shortlist: ACWA Power/i });
    expect(acwaMoveButton).toBeDisabled();

    // A write on Gulf's own row — a different id — starts and fully settles while ACWA's is still
    // pending. Before the fix this shared one busy id and overwrote ACWA's the moment Gulf's started.
    await pickStatus(/^Status for Yasmin El-Sayed:/, "Interested");
    await waitFor(() => expect(candidatesApi.changeCandidateStatus).toHaveBeenCalled());

    expect(acwaMoveButton).toBeDisabled();

    resolveMarkNoExecutiveFound?.({ ...acwa, noExecutiveFound: true });
    await waitFor(() => expect(acwaMoveButton).not.toBeDisabled());
  });

  it("confirms a removal, and says the company itself is not deleted", async () => {
    vi.mocked(triageApi.deleteTriageCompany).mockResolvedValue(undefined);
    renderStage();

    await screen.findByText("ACWA Power");
    await userEvent.click(screen.getByRole("button", { name: /Remove ACWA Power from this mandate/i }));

    // The distinction the dialog exists to make: this drops a decision, not a company. Deleting from
    // the Apollo universe is not something the product can do, and must not be what the copy implies.
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/company itself is not deleted/i)).toBeInTheDocument();
    expect(triageApi.deleteTriageCompany).not.toHaveBeenCalled();

    await userEvent.click(within(dialog).getByRole("button", { name: /Remove from mandate/i }));
    await waitFor(() =>
      expect(triageApi.deleteTriageCompany).toHaveBeenCalledWith("p1", "u1", { expectedExecutives: 0 }),
    );
  });

  it("warns that a company's executives, on any stage, go with it, and says so to the server", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.query === undefined && !scope.unmapped && !scope.triageStatus
        ? [yasmin, { ...yasmin, id: "c2", fullName: "Omar Haddad", triageStatus: "declined" }]
        : []),
    );
    vi.mocked(triageApi.deleteTriageCompany).mockResolvedValue(undefined);
    renderStage();

    await screen.findByText("ACWA Power");
    await userEvent.click(screen.getByRole("button", { name: /Remove ACWA Power from this mandate/i }));

    const dialog = await screen.findByRole("dialog");
    expect(await within(dialog).findByText(/ACWA Power has 2 executives\. Removing the company removes all of them/))
      .toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole("button", { name: /Remove from mandate/i }));
    await waitFor(() =>
      expect(triageApi.deleteTriageCompany).toHaveBeenCalledWith("p1", "u1", { expectedExecutives: 2 }),
    );
  });

  it("takes a company the market already carries by its universe id", async () => {
    vi.mocked(companiesApi.searchCompanies).mockResolvedValue({
      companies: [
        { apolloAccountId: "a7", companyName: "ACWA Power", industry: "oil & energy",
          companyCity: "Riyadh", companyCountry: "Saudi Arabia", website: null, logoUrl: null,
          numEmployees: 3000 },
      ],
    });
    vi.mocked(triageApi.addMarketCompany).mockResolvedValue({ ...acwa, status: "shortlisted" });
    renderStage("shortlisted");

    await screen.findByRole("table", { name: /Shortlisted companies/i });
    await openCreate();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Add company/i }));

    const dialog = await screen.findByRole("dialog", { name: /Add a company/i });
    await userEvent.type(within(dialog).getByLabelText(/Company name/i), "acwa");
    await userEvent.click(await within(dialog).findByRole("button", { name: /ACWA Power/i }));

    // The record is shown before it is taken — and shown, not offered for editing: these fields
    // belong to the export, and the server resolves them from the universe whatever this screen has.
    expect(await within(dialog).findByText("$6B")).toBeInTheDocument();
    expect(within(dialog).getByText("3,000")).toBeInTheDocument();
    expect(within(dialog).getByText("2004")).toBeInTheDocument();
    expect(within(dialog).getByText(/desalination plants/i)).toBeInTheDocument();
    expect(within(dialog).queryByLabelText(/^Employees$/i)).not.toBeInTheDocument();
    expect(within(dialog).queryByLabelText(/^Sector$/i)).not.toBeInTheDocument();

    await userEvent.type(within(dialog).getByLabelText(/^Note/i), "Met their CFO");
    await userEvent.click(within(dialog).getByRole("button", { name: /^Add company$/i }));

    // A company the market holds is taken by id and never re-typed: the server resolves the snapshot,
    // so the row keeps the export's figures and a Source badge that means what it says.
    await waitFor(() =>
      expect(triageApi.addMarketCompany).toHaveBeenCalledWith("p1", "a7", {
        status: "shortlisted",
        note: "Met their CFO",
      }),
    );
    expect(triageApi.captureCompany).not.toHaveBeenCalled();
  });

  it("keeps the by-hand door open when the market cannot be searched", async () => {
    vi.mocked(companiesApi.searchCompanies).mockRejectedValue(new Error("500"));
    vi.mocked(triageApi.captureCompany).mockResolvedValue({ ...acwa, source: "manual" });
    renderStage();

    await screen.findByRole("table", { name: /In universe companies/i });
    await openCreate();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Add company/i }));

    const dialog = await screen.findByRole("dialog", { name: /Add a company/i });
    await userEvent.type(within(dialog).getByLabelText(/Company name/i), "A Quiet Family Holding");

    // A company the export does not carry is the case this door exists for, so a universe that
    // cannot be reached must not be what closes it. The label says what is uncertain instead.
    const byHand = await within(dialog).findByRole("button", { name: /could not be searched/i });
    expect(within(dialog).getByText(/Try again in a moment/i)).toBeInTheDocument();

    await userEvent.click(byHand);
    expect(within(dialog).getByLabelText(/Company name/i)).toHaveValue("A Quiet Family Holding");
  });

  it("captures a hand-typed company into the stage being viewed", async () => {
    vi.mocked(triageApi.captureCompany).mockResolvedValue({
      ...acwa, id: "u2", apolloAccountId: null, source: "manual", status: "shortlisted",
      companyName: "Gulf Industrial",
    });
    renderStage("shortlisted");

    await screen.findByRole("table", { name: /Shortlisted companies/i });
    await openCreate();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Add company/i }));

    const dialog = await screen.findByRole("dialog", { name: /Add a company/i });
    await userEvent.type(within(dialog).getByLabelText(/Company name/i), "Gulf Industrial");
    // The market answers nothing, so the escape hatch is the only way on — and it carries the name
    // that was already typed rather than asking for it twice.
    await userEvent.click(await within(dialog).findByRole("button", { name: /as a new company/i }));

    expect(within(dialog).getByLabelText(/Company name/i)).toHaveValue("Gulf Industrial");
    await userEvent.type(within(dialog).getByLabelText(/^Employees$/i), "2400");

    // Typed, then picked — the taxonomy runs to 148 industries, so the box is searched rather than
    // scrolled, the way the Strategy filter offers the same values.
    await userEvent.type(within(dialog).getByLabelText(/^Sector$/i), "oil");
    expect(within(dialog).queryByRole("option", { name: /Manufacturing/i })).not.toBeInTheDocument();
    await userEvent.click(await within(dialog).findByRole("option", { name: /Oil & Energy/i }));

    await userEvent.type(within(dialog).getByLabelText(/^Country$/i), "saudi");
    await userEvent.click(await within(dialog).findByRole("option", { name: /Saudi Arabia/i }));

    await userEvent.click(within(dialog).getByRole("button", { name: /^Add company$/i }));

    await waitFor(() =>
      expect(triageApi.captureCompany).toHaveBeenCalledWith("p1", expect.objectContaining({
        companyName: "Gulf Industrial",
        source: "manual",
        // Added while looking at the shortlist means shortlisted — not bounced to the universe.
        status: "shortlisted",
        numEmployees: 2400,
        // Picked from the market's own vocabulary, so a hand-typed company files under the names the
        // Strategy filter searches by rather than one reader's wording of them.
        industry: "oil & energy",
        companyCountry: "Saudi Arabia",
      })),
    );
  });

  it("leaves a blank number out rather than sending it as zero", async () => {
    vi.mocked(triageApi.captureCompany).mockResolvedValue({ ...acwa, source: "manual" });
    renderStage();

    await screen.findByRole("table", { name: /In universe companies/i });
    await openCreate();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Add company/i }));

    const dialog = await screen.findByRole("dialog", { name: /Add a company/i });
    await userEvent.type(within(dialog).getByLabelText(/Company name/i), "Quiet Holdings");
    await userEvent.click(await within(dialog).findByRole("button", { name: /as a new company/i }));
    await userEvent.click(within(dialog).getByRole("button", { name: /^Add company$/i }));

    // "No published headcount" and "a headcount of zero" are different claims about a company.
    await waitFor(() => expect(triageApi.captureCompany).toHaveBeenCalled());
    const payload = vi.mocked(triageApi.captureCompany).mock.calls[0][1];
    expect(payload.numEmployees).toBeUndefined();
    expect(payload.annualRevenue).toBeUndefined();
  });

  it("keeps a sector the taxonomy does not carry rather than clearing it on save", async () => {
    const captured: TriageCompany = {
      ...acwa, source: "extension", apolloAccountId: null, industry: "widget assembly",
    };
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ companies: [captured] }));
    vi.mocked(triageApi.editTriageCompany).mockResolvedValue(captured);
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const dialog = await screen.findByRole("dialog", { name: /ACWA Power/i });
    await userEvent.click(within(dialog).getByRole("button", { name: /Edit ACWA Power/i }));

    // The plugin reads whatever a page publishes, so a captured sector need not be one of Apollo's.
    // A select that silently dropped it would clear a field the consultant never touched.
    expect(within(dialog).getByLabelText(/^Sector$/i)).toHaveValue("widget assembly");
    await userEvent.click(within(dialog).getByRole("button", { name: /Save changes/i }));

    await waitFor(() =>
      expect(triageApi.editTriageCompany).toHaveBeenCalledWith("p1", "u1", expect.objectContaining({
        industry: "widget assembly",
      })),
    );
  });

  it("shows a refused read as a failure, not as an empty stage", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockRejectedValue(new Error("403"));
    renderStage();

    // A 403 rendered as "nothing here" states as fact a number the caller was not allowed to read.
    expect(await screen.findByText(/could not be loaded/i)).toBeInTheDocument();
    expect(screen.queryByText(/No companies in the universe yet/i)).not.toBeInTheDocument();
  });

  it("points an empty universe at Strategy rather than showing the market", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
      pageOf({ companies: [], totalCount: 0, counts: { inUniverse: 0, shortlisted: 0, declined: 0 } }),
    );
    renderStage();

    expect(await screen.findByText(/No companies in the universe yet/i)).toBeInTheDocument();
  });

  it("opens a new executive on the currency the brief is quoted in", async () => {
    renderStage();
    await screen.findByText("ACWA Power");

    await openCreate();
    await userEvent.click(screen.getByRole("menuitem", { name: "Add executive" }));

    expect(await screen.findByText(/^From brief$/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/^Currency$/i)).toHaveTextContent("SAR Saudi Riyal");
  });

  it("never asks a client representative's page view for the brief", async () => {
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(representative);
    renderStage("universe");

    expect(await screen.findByText("ACWA Power")).toBeInTheDocument();
    // Reading the brief drafts and saves one for a mandate that has none, and a seat that cannot add
    // an executive has nothing to default a currency for.
    await waitFor(() => expect(positionApi.getBriefCompensation).not.toHaveBeenCalled());
  });

  it("gives a client representative the grid and none of the writes", async () => {
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(representative);
    renderStage("universe");

    expect(await screen.findByText("ACWA Power")).toBeInTheDocument();
    // Mirrors the server: reading is WORK_VIEW, every write is WORK_EXECUTE. Offering the buttons
    // would only ever earn a 403.
    await waitFor(() =>
      expect(screen.queryByRole("button", { name: /Shortlist: ACWA Power/i })).not.toBeInTheDocument(),
    );
    expect(screen.queryByRole("button", { name: /^Create/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("checkbox", { name: "Select ACWA Power" })).not.toBeInTheDocument();
  });

  it("exports the stage on screen, narrowed by whatever the search box holds", async () => {
    renderStage("shortlisted");

    const grid = await screen.findByRole("table", { name: /Shortlisted companies/i });
    await screen.findByText("ACWA Power");
    await userEvent.click(within(grid).getByRole("button", { name: "Company column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by company name" }), "acwa");
    // The grid searches on a 300ms debounce; the export carries the same term, so the press has to
    // come after the grid itself has caught up.
    await waitFor(() =>
      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[4]).toBe("acwa"));
    await userEvent.type(screen.getByRole("searchbox", { name: /^Search companies/ }), "finance");
    await waitFor(() =>
      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[7]).toBe("finance"));
    await openAdvanced();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Export CSV/ }));

    // The stage and the search travel; the page the grid happens to be showing does not, because the
    // file is the whole stage rather than one page of it.
    await waitFor(() =>
      expect(exportApi.saveCompaniesCsv).toHaveBeenCalledWith(
        "p1", "shortlisted",
        { search: "finance", query: "acwa", executiveQuery: "", executiveStatuses: [] },
        ["Acme Corp", "CFO", "Shortlisted"]),
    );
  });

  it("offers the export to a client representative, who may read this grid", async () => {
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(representative);
    renderStage();

    await screen.findByText("ACWA Power");
    // WORK_VIEW on the server, so the item is outside the write gate the others sit behind.
    await openAdvanced();
    expect(screen.getByRole("menuitem", { name: /^Export CSV/ })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /Import/ })).not.toBeInTheDocument();
  });

  it("says so rather than throwing when the export is refused", async () => {
    vi.mocked(exportApi.saveCompaniesCsv).mockRejectedValue(
      new ApiRequestError({
        code: "VALIDATION_FAILED", detail: "too large", status: 400, correlationId: "c1" }));
    renderStage();

    await screen.findByText("ACWA Power");
    await openAdvanced();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Export CSV/ }));

    expect(await screen.findByRole("alert")).toBeInTheDocument();
  });

  it("redirects an unknown stage instead of rendering an empty grid for it", async () => {
    renderStage("nonsense");

    expect(await screen.findByRole("table", { name: /In universe companies/i })).toBeInTheDocument();
  });

  it("offers the empty slot on a company with nobody mapped", async () => {
    renderStage();

    await screen.findByText("ACWA Power");
    // A company nobody has looked at yet is the most useful thing this grid shows, so its executive
    // cell is the invitation rather than a dash.
    expect(screen.getByRole("button", { name: /Add an executive at ACWA Power/i })).toBeInTheDocument();
  });

  it("gives every executive at a company its own row, with the company repeated", async () => {
    // Scope-aware: the page runs two reads — the people at this page's companies, and the ones
    // mapped to no company at all — and answering both with the same list would not be a mapping.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(
        scope.unmapped ? [] : [yasmin, { ...yasmin, id: "c2", fullName: "Omar Haddad", title: "CFO" }],
      ),
    );
    renderStage();

    expect(await screen.findByText("Yasmin El-Sayed")).toBeInTheDocument();
    expect(screen.getByText("Omar Haddad")).toBeInTheDocument();
    // Two people at one company is two lines, and the company is on both of them.
    expect(screen.getAllByText("ACWA Power")).toHaveLength(2);
    // With somebody mapped there is no empty slot left on that company.
    expect(screen.queryByRole("button", { name: /Add an executive at ACWA Power/i })).not.toBeInTheDocument();
  });

  it("locates a line by its executive, not by their employer's head office", async () => {
    // A line is a person at a company: a Dubai-based executive of a Riyadh company is in Dubai, and
    // the plugin captures exactly that pairing.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(
        scope.unmapped
          ? []
          : [{ ...yasmin, locationCountry: "United Arab Emirates", locationCity: "Dubai" }],
      ),
    );
    renderStage();

    // The people are a second read: wait for the executive on the line before reading its location,
    // or the assertion lands on the company-only render that precedes it.
    await screen.findByText("Yasmin El-Sayed");
    const grid = screen.getByRole("table", { name: /In universe companies/i });
    expect(within(grid).getByText("United Arab Emirates")).toBeInTheDocument();
    expect(within(grid).getByText("Dubai")).toBeInTheDocument();
    expect(within(grid).queryByText("Saudi Arabia")).not.toBeInTheDocument();
    expect(within(grid).queryByText("Riyadh")).not.toBeInTheDocument();
  });

  it("takes the executive's location as a unit rather than field by field", async () => {
    // Half of one location and half of the other would read as a place neither of them is.
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [{ ...yasmin, locationCity: "Dubai" }]),
    );
    renderStage();

    await screen.findByText("Yasmin El-Sayed");
    const grid = screen.getByRole("table", { name: /In universe companies/i });
    expect(within(grid).getByText("Dubai")).toBeInTheDocument();
    expect(within(grid).queryByText("Saudi Arabia")).not.toBeInTheDocument();
  });

  it("falls back to the company's head office where no executive says otherwise", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    renderStage();

    await screen.findByText("Yasmin El-Sayed");
    const grid = screen.getByRole("table", { name: /In universe companies/i });
    expect(within(grid).getByText("Saudi Arabia")).toBeInTheDocument();
    expect(within(grid).getByText("Riyadh")).toBeInTheDocument();
  });

  it("draws a repeated company the same on every line, each line's actions its own person's", async () => {
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
      pageOf({ companies: [{ ...acwa, logoUrl: "https://logo.example/acwa.png" }] }),
    );
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(
        scope.unmapped ? [] : [yasmin, { ...yasmin, id: "c2", fullName: "Omar Haddad", title: "CFO" }],
      ),
    );
    renderStage();

    await screen.findByText("Omar Haddad");
    // The second line used to be an indented grey caption without the logo, which read as a company
    // that could not be opened or acted on. Each line is a person; the company is whole on all of them.
    const opens = screen.getAllByRole("button", { name: /Open ACWA Power/i });
    expect(opens).toHaveLength(2);
    for (const open of opens) {
      expect(within(open).getByRole("presentation", { hidden: true })).toHaveAttribute(
        "src",
        "https://logo.example/acwa.png",
      );
    }
    // #903: a line's buttons used to be its company's, so declining one person declined everyone there.
    expect(screen.getByRole("button", { name: "Shortlist: Yasmin El-Sayed" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Shortlist: Omar Haddad" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Shortlist: ACWA Power/i })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Remove ACWA Power from this mandate/i })).not.toBeInTheDocument();
  });

  it("offers no Decline on an executive's line: a company is declined whole, from its drawer", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    renderStage();

    await screen.findByRole("button", { name: /Remove Yasmin El-Sayed from this mandate/i });
    expect(screen.queryByRole("button", { name: /^Decline:/ })).not.toBeInTheDocument();
  });

  it("declines a company nobody is mapped at straight from its drawer", async () => {
    vi.mocked(triageApi.updateTriageCompany).mockResolvedValue({ ...acwa, status: "declined" });
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    await userEvent.click(within(panel).getByRole("button", { name: "Decline" }));

    await waitFor(() =>
      expect(triageApi.updateTriageCompany).toHaveBeenCalledWith("p1", "u1", { status: "declined", executiveIds: [] }),
    );
    expect(screen.queryByRole("dialog", { name: /Decline ACWA Power/ })).not.toBeInTheDocument();
    expect(await screen.findByText("ACWA Power moved to declined")).toBeInTheDocument();
  });

  it("asks before declining a company with executives, and declines everyone at it, whatever their stage", async () => {
    const omar = { ...yasmin, id: "c2", fullName: "Omar Haddad", title: "CFO", triageStatus: "shortlisted" as const };
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : scope.triageStatus ? [yasmin] : [yasmin, omar]),
    );
    vi.mocked(triageApi.updateTriageCompany).mockResolvedValue({ ...acwa, status: "declined" });
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    await userEvent.click(within(panel).getByRole("button", { name: "Decline" }));

    const dialog = await screen.findByRole("dialog", { name: "Decline ACWA Power?" });
    expect(within(dialog).getByText(/ACWA Power has 2 executives/)).toBeInTheDocument();
    expect(triageApi.updateTriageCompany).not.toHaveBeenCalled();
    await userEvent.click(within(dialog).getByRole("button", { name: "Decline company" }));

    await waitFor(() =>
      expect(triageApi.updateTriageCompany).toHaveBeenCalledWith("p1", "u1", {
        status: "declined",
        executiveIds: ["c1", "c2"],
      }),
    );
    expect(await screen.findByText("ACWA Power and 2 executives moved to declined")).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole("dialog", { name: "Decline ACWA Power?" })).not.toBeInTheDocument());
  });

  it("declines nothing when the dialog is cancelled", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    await userEvent.click(within(panel).getByRole("button", { name: "Decline" }));
    const dialog = await screen.findByRole("dialog", { name: "Decline ACWA Power?" });
    expect(within(dialog).getByText(/ACWA Power has 1 executive\./)).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole("button", { name: "Cancel" }));

    expect(screen.queryByRole("dialog", { name: "Decline ACWA Power?" })).not.toBeInTheDocument();
    expect(triageApi.updateTriageCompany).not.toHaveBeenCalled();
  });

  describe("the Declined page", () => {
    const declinedAcwa = { ...acwa, status: "declined" as const };
    const declinedYasmin = { ...yasmin, triageStatus: "declined" as const };

    beforeEach(() => {
      vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ companies: [declinedAcwa] }));
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(scope.unmapped ? [] : [declinedYasmin]),
      );
    });

    it("brings the company back with everyone at it from any of its lines", async () => {
      vi.mocked(triageApi.updateTriageCompany).mockResolvedValue({ ...acwa, status: "inUniverse" });
      renderStage("declined");

      await userEvent.click(await screen.findByRole("button", { name: "Back to universe: ACWA Power" }));

      await waitFor(() =>
        expect(triageApi.updateTriageCompany).toHaveBeenCalledWith("p1", "u1", {
          status: "inUniverse",
          executiveIds: ["c1"],
        }),
      );
      expect(candidatesApi.moveCandidateToStage).not.toHaveBeenCalled();
    });

    it("lists what was ruled out and offers nothing but Back to universe", async () => {
      renderStage("declined");

      await screen.findByRole("button", { name: "Back to universe: ACWA Power" });
      expect(screen.queryByRole("button", { name: /Remove .* from this mandate/ })).not.toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /^Create/ })).not.toBeInTheDocument();
      expect(screen.queryByRole("combobox", { name: /Status for Yasmin/ })).not.toBeInTheDocument();

      await userEvent.click(screen.getByRole("button", { name: /Open ACWA Power/i }));
      const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
      expect(within(panel).getByRole("button", { name: "Back to universe" })).toBeInTheDocument();
      expect(within(panel).queryByRole("button", { name: "Remove" })).not.toBeInTheDocument();
      expect(within(panel).queryByRole("button", { name: /Add an executive/ })).not.toBeInTheDocument();
    });
  });

  describe("ticked companies", () => {
    const tickedBar = () => screen.getByRole("region", { name: "1 company selected" });

    it("offers Decline and Remove for the ticked companies to anyone who may work the position", async () => {
      renderStage();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));

      expect(within(tickedBar()).getByRole("button", { name: "Decline" })).toBeInTheDocument();
      expect(within(tickedBar()).getByRole("button", { name: "Remove…" })).toBeInTheDocument();
    });

    it("removes them in one request, naming everyone who goes with them first", async () => {
      vi.mocked(triageApi.countExecutivesAcross).mockResolvedValue(2);
      vi.mocked(triageApi.removeTriageCompanies).mockResolvedValue({ removed: 1, executivesRemoved: 2, skipped: 0 });
      renderStage();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));
      await userEvent.click(within(tickedBar()).getByRole("button", { name: "Remove…" }));

      const dialog = await screen.findByRole("dialog", { name: "Remove 1 company?" });
      expect(await within(dialog).findByText(/Everyone mapped at them, 2 executives, is removed/)).toBeInTheDocument();
      expect(triageApi.countExecutivesAcross).toHaveBeenCalledWith("p1", ["u1"]);
      expect(triageApi.removeTriageCompanies).not.toHaveBeenCalled();

      await userEvent.click(within(dialog).getByRole("button", { name: "Remove from mandate" }));
      await waitFor(() => expect(triageApi.removeTriageCompanies).toHaveBeenCalledWith("p1", ["u1"], 2));
      expect(await screen.findByText("1 company and 2 executives removed from this mandate")).toBeInTheDocument();
      expect(screen.queryByRole("region", { name: /selected/ })).not.toBeInTheDocument();
    });

    it("declines them, and the Undo brings back exactly the people the move took", async () => {
      vi.mocked(triageApi.countExecutivesAcross).mockResolvedValue(1);
      vi.mocked(triageApi.moveTriageCompanies).mockResolvedValue({
        moved: [{ triageCompanyId: "u1", from: "inUniverse", executiveIds: ["c1"] }],
        skipped: 0,
      });
      renderStage();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));
      await userEvent.click(within(tickedBar()).getByRole("button", { name: "Decline" }));
      const dialog = await screen.findByRole("dialog", { name: "Decline 1 company?" });
      expect(await within(dialog).findByText(/Everyone mapped at them, 1 executive, is declined/)).toBeInTheDocument();
      await userEvent.click(within(dialog).getByRole("button", { name: "Decline company" }));

      await waitFor(() =>
        expect(triageApi.moveTriageCompanies).toHaveBeenCalledWith("p1", "declined", [{ triageCompanyId: "u1" }]),
      );
      expect(await screen.findByText("1 company moved to declined")).toBeInTheDocument();

      await userEvent.click(screen.getByRole("button", { name: "Undo" }));
      await waitFor(() =>
        expect(triageApi.moveTriageCompanies).toHaveBeenLastCalledWith("p1", "inUniverse", [
          { triageCompanyId: "u1", executiveIds: ["c1"] },
        ]),
      );
    });

    it("never lets a failed count read as nobody", async () => {
      vi.mocked(triageApi.countExecutivesAcross).mockRejectedValue(new Error("offline"));
      renderStage();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));
      await userEvent.click(within(tickedBar()).getByRole("button", { name: "Decline" }));

      const dialog = await screen.findByRole("dialog", { name: "Decline 1 company?" });
      expect(await within(dialog).findByRole("alert")).toHaveTextContent(/could not count the executives/);
      expect(within(dialog).getByRole("button", { name: "Decline company" })).toBeDisabled();
      expect(triageApi.moveTriageCompanies).not.toHaveBeenCalled();
    });

    it("leaves out a company shown here only for someone moved to this stage on their own", async () => {
      vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
        pageOf({ companies: [{ ...acwa, status: "declined" as const }] }),
      );
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(scope.unmapped ? [] : [yasmin]),
      );
      renderStage();

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select Yasmin El-Sayed at ACWA Power" }));

      expect(screen.queryByRole("region", { name: /selected/ })).not.toBeInTheDocument();
    });

    it("offers the Declined page nothing for them but Back to universe", async () => {
      vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(
        pageOf({ companies: [{ ...acwa, status: "declined" as const }] }),
      );
      vi.mocked(triageApi.moveTriageCompanies).mockResolvedValue({
        moved: [{ triageCompanyId: "u1", from: "declined", executiveIds: [] }],
        skipped: 0,
      });
      renderStage("declined");

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));
      expect(within(tickedBar()).queryByRole("button", { name: "Remove…" })).not.toBeInTheDocument();
      await userEvent.click(within(tickedBar()).getByRole("button", { name: "Back to universe" }));

      await waitFor(() =>
        expect(triageApi.moveTriageCompanies).toHaveBeenCalledWith("p1", "inUniverse", [{ triageCompanyId: "u1" }]),
      );
      expect(await screen.findByText("1 company moved to the universe")).toBeInTheDocument();
    });
  });

  it("removes one executive from their line, never their company", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    vi.mocked(candidatesApi.deleteCandidate).mockResolvedValue(undefined);
    renderStage();

    await userEvent.click(
      await screen.findByRole("button", { name: /Remove Yasmin El-Sayed from this mandate/i }),
    );
    const dialog = await screen.findByRole("dialog", { name: /Remove Yasmin El-Sayed/i });
    await userEvent.click(within(dialog).getByRole("button", { name: /Remove from mandate/i }));

    await waitFor(() => expect(candidatesApi.deleteCandidate).toHaveBeenCalledWith("p1", yasmin.id));
    expect(triageApi.deleteTriageCompany).not.toHaveBeenCalled();
  });

  it("offers to take the company with its only executive, and sends that only when ticked", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    vi.mocked(candidatesApi.deleteCandidate).mockResolvedValue(undefined);
    renderStage();

    await userEvent.click(
      await screen.findByRole("button", { name: /Remove Yasmin El-Sayed from this mandate/i }),
    );
    const dialog = await screen.findByRole("dialog", { name: /Remove Yasmin El-Sayed/i });
    const alsoCompany = await within(dialog).findByRole("checkbox", { name: /Also remove ACWA Power/i });
    expect(alsoCompany).not.toBeChecked();
    await userEvent.click(alsoCompany);
    await userEvent.click(within(dialog).getByRole("button", { name: /Remove from mandate/i }));

    await waitFor(() =>
      expect(candidatesApi.deleteCandidate).toHaveBeenCalledWith("p1", yasmin.id, { withCompany: true }),
    );
  });

  it("asks only for the people at the companies on this page", async () => {
    renderStage();

    await screen.findByText("ACWA Power");
    await waitFor(() =>
      expect(candidatesApi.getCandidates).toHaveBeenCalledWith(
        "p1",
        { triageCompanyIds: ["u1"], query: "", search: "", triageStatus: "inUniverse" },
        expect.anything(),
      ),
    );
  });

  it("maps a new executive at the company whose row was used", async () => {
    vi.mocked(candidatesApi.createCandidate).mockResolvedValue({ ...yasmin, id: "c3" });
    renderStage();

    await screen.findByText("ACWA Power");
    await userEvent.click(screen.getByRole("button", { name: /Add an executive at ACWA Power/i }));

    const drawer = await screen.findByRole("dialog", { name: /Add executive/i });
    // The employer comes from the row, not from typing: the mapping and the name must not disagree.
    expect(within(drawer).getByLabelText(/^Employer$/i)).toHaveValue("ACWA Power");

    await userEvent.type(within(drawer).getByLabelText(/Full name/i), "Yasmin El-Sayed");
    await userEvent.click(within(drawer).getByRole("button", { name: /^Add executive$/i }));

    await waitFor(() =>
      expect(candidatesApi.createCandidate).toHaveBeenCalledWith(
        "p1",
        expect.objectContaining({ fullName: "Yasmin El-Sayed", triageCompanyId: "u1" }),
      ),
    );
  });

  it("reopens the executive a link or a refresh names, from the URL alone", async () => {
    vi.mocked(candidatesApi.getCandidate).mockResolvedValue(yasmin);
    render(stageTree("universe", project, `?candidate=${yasmin.id}`));

    const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
    expect(within(drawer).getByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    expect(candidatesApi.getCandidate).toHaveBeenCalledWith("p1", yasmin.id, expect.anything());
  });

  it("says so and stays on the grid when the executive a link names is gone", async () => {
    vi.mocked(candidatesApi.getCandidate).mockRejectedValue(new Error("gone"));
    render(stageTree("universe", project, "?candidate=missing"));

    expect((await screen.findAllByText("ACWA Power")).length).toBeGreaterThan(0);
    await waitFor(() => expect(candidatesApi.getCandidate).toHaveBeenCalled());
    expect(screen.queryByRole("dialog", { name: /Yasmin El-Sayed/i })).not.toBeInTheDocument();
  });

  it("steps along the grid's executives with Previous and Next, and with J and K", async () => {
    const omar: Candidate = { ...yasmin, id: "c2", fullName: "Omar Saleh" };
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin, omar]),
    );
    vi.mocked(candidatesApi.getCandidate).mockImplementation(async (_project, id) => (id === omar.id ? omar : yasmin));
    renderStage();

    await userEvent.click(
      await screen.findByRole("button", {
        name: (name) => /Yasmin El-Sayed/i.test(name) && !name.includes(":") && !name.startsWith("Remove"),
      }),
    );
    let drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
    expect(within(drawer).getByRole("button", { name: "Previous executive" })).toBeDisabled();

    await userEvent.click(within(drawer).getByRole("button", { name: "Next executive" }));
    drawer = await screen.findByRole("dialog", { name: /Omar Saleh/i });
    expect(within(drawer).getByRole("heading", { name: "Omar Saleh" })).toBeInTheDocument();
    expect(within(drawer).getByRole("button", { name: "Next executive" })).toBeDisabled();

    await userEvent.keyboard("k");
    expect(await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i })).toBeInTheDocument();
    await userEvent.keyboard("j");
    expect(await screen.findByRole("dialog", { name: /Omar Saleh/i })).toBeInTheDocument();
  });

  it("holds J and K while a window is open over the record, as Escape would close that window first", async () => {
    const omar: Candidate = { ...yasmin, id: "c2", fullName: "Omar Saleh" };
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin, omar]),
    );
    vi.mocked(candidatesApi.getCandidate).mockImplementation(async (_project, id) => (id === omar.id ? omar : yasmin));
    render(stageTree("universe", project, `?candidate=${yasmin.id}`));

    const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
    await within(drawer).findByRole("button", { name: "Next executive" });
    await userEvent.click(within(drawer).getByRole("button", { name: /^Status: / }));
    await screen.findByRole("listbox");

    fireEvent.keyDown(document.body, { key: "j" });
    expect(screen.getByRole("dialog", { name: /Yasmin El-Sayed/i })).toBeInTheDocument();
    expect(screen.queryByRole("dialog", { name: /Omar Saleh/i })).not.toBeInTheDocument();

    await userEvent.keyboard("{Escape}");
    await waitFor(() => expect(screen.queryByRole("listbox")).not.toBeInTheDocument());
    fireEvent.keyDown(document.body, { key: "j" });
    expect(await screen.findByRole("dialog", { name: /Omar Saleh/i })).toBeInTheDocument();
  });

  it("holds Previous and Next while an edit is open, which a step would drop", async () => {
    const omar: Candidate = { ...yasmin, id: "c2", fullName: "Omar Saleh" };
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin, omar]),
    );
    vi.mocked(candidatesApi.getCandidate).mockResolvedValue(yasmin);
    renderStage();

    await userEvent.click(
      await screen.findByRole("button", {
        name: (name) => /Yasmin El-Sayed/i.test(name) && !name.includes(":") && !name.startsWith("Remove"),
      }),
    );
    const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
    await userEvent.click(within(drawer).getByRole("button", { name: /Edit details/i }));

    expect(within(drawer).getByRole("button", { name: "Next executive" })).toBeDisabled();
  });

  describe("the Executives view", () => {
    const omar: Candidate = { ...yasmin, id: "c2", fullName: "Omar Saleh", title: "CFO" };
    beforeEach(() => {
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(scope.unmapped ? [] : [yasmin, omar]),
      );
      vi.mocked(candidatesApi.getCandidate).mockImplementation(async (_project, id) => (id === omar.id ? omar : yasmin));
    });

    const openFullPageFromPeek = async () => {
      await userEvent.click(
        await screen.findByRole("button", {
          name: (name) => /Yasmin El-Sayed/i.test(name) && !name.includes(":") && !name.startsWith("Remove"),
        }),
      );
      const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
      await userEvent.click(within(drawer).getByRole("button", { name: "Open full page" }));
      return screen.findByRole("navigation", { name: "In universe executives" });
    };

    it("opens from the peek as the grid's executives beside the record, and Back to Table returns to the peek on whoever is open", async () => {
      renderStage();
      const list = await openFullPageFromPeek();

      expect(within(list).getByRole("button", { name: /Yasmin El-Sayed/ })).toHaveAttribute("aria-current", "true");
      expect(within(list).getByText("CFO · ACWA Power")).toBeInTheDocument();
      expect(screen.queryByRole("dialog", { name: /Yasmin El-Sayed/i })).not.toBeInTheDocument();
      const record = screen.getByRole("region", { name: "Executive record" });
      expect(within(record).queryByRole("button", { name: "Close" })).not.toBeInTheDocument();

      await userEvent.click(within(list).getByRole("button", { name: /Omar Saleh/ }));
      expect(await within(record).findByRole("heading", { name: "Omar Saleh" })).toBeInTheDocument();

      await userEvent.click(screen.getByRole("button", { name: "Back to Table" }));
      expect(await screen.findByRole("dialog", { name: /Omar Saleh/i })).toBeInTheDocument();
      expect(screen.queryByRole("navigation", { name: "In universe executives" })).not.toBeInTheDocument();
    });

    it("leaves for the peek on Esc, on the one it was opened for", async () => {
      renderStage();
      await openFullPageFromPeek();

      await userEvent.keyboard("{Escape}");
      expect(await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i })).toBeInTheDocument();
      expect(screen.queryByRole("navigation", { name: "In universe executives" })).not.toBeInTheDocument();
    });

    it("opens the Executives view on the page's first executive when chosen from the view switch", async () => {
      renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Executives" }));
      const record = await screen.findByRole("region", { name: "Executive record" });
      expect(await within(record).findByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /^Back to/ })).not.toBeInTheDocument();

      await userEvent.keyboard("{Escape}");
      expect(screen.getByRole("navigation", { name: "In universe executives" })).toBeInTheDocument();
    });

    it("opens the company from a record the view switch opened, with no way back to a view it never left", async () => {
      renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Executives" }));
      const record = await screen.findByRole("region", { name: "Executive record" });
      await within(record).findByRole("heading", { name: "Yasmin El-Sayed" });
      await userEvent.click(within(record).getByRole("button", { name: "ACWA Power" }));

      expect(await screen.findByRole("dialog", { name: /ACWA Power/i })).toBeInTheDocument();
      expect(screen.getByRole("region", { name: "Executive record" })).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /^Back to/ })).not.toBeInTheDocument();
    });

    it("opens the old full-page link as the Executives view, stepping with J and K", async () => {
      render(stageTree("universe", project, `?candidate=${omar.id}&record=page`));

      const record = await screen.findByRole("region", { name: "Executive record" });
      expect(await within(record).findByRole("heading", { name: "Omar Saleh" })).toBeInTheDocument();
      expect(screen.getByRole("radio", { name: "Executives" })).toBeChecked();
      await userEvent.keyboard("k");
      expect(await within(record).findByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    });

    it("closes the narrow screen's list overlay with Esc", async () => {
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const listButton = await screen.findByRole("button", { name: "List" });
      await userEvent.click(listButton);
      expect(listButton).toHaveAttribute("aria-expanded", "true");

      await userEvent.keyboard("{Escape}");
      expect(listButton).toHaveAttribute("aria-expanded", "false");
      expect(screen.getByRole("navigation", { name: "In universe executives" })).toBeInTheDocument();
    });

    it("keeps Back to Table for someone who has left the grid, here by a status change", async () => {
      vi.mocked(candidatesApi.changeCandidateStatus).mockImplementation(async () => {
        vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
          peopleOf(scope.unmapped ? [] : [omar]),
        );
        return { ...yasmin, status: "interested" };
      });
      renderStage();

      const list = await openFullPageFromPeek();
      await within(list).findByRole("button", { name: /Yasmin El-Sayed/ });
      await pickStatus(/^Status: /, "Interested", screen.getByRole("complementary", { name: "Details" }));

      await waitFor(() => expect(within(list).queryByRole("button", { name: /Yasmin El-Sayed/ })).not.toBeInTheDocument());
      const record = screen.getByRole("region", { name: "Executive record" });
      expect(screen.getByRole("button", { name: "Back to Table" })).toBeInTheDocument();
      expect(screen.queryByRole("button", { name: "Next executive" })).not.toBeInTheDocument();
      expect(within(record).queryByRole("button", { name: "Close" })).not.toBeInTheDocument();
    });

    it("names the status beside each row's dot for a screen reader", async () => {
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const list = await screen.findByRole("navigation", { name: "In universe executives" });
      const row = await within(list).findByRole("button", { name: /Omar Saleh/ });
      expect(row).toHaveAccessibleName(expect.stringMatching(/Omar Saleh.*CFO · ACWA Power.+/));
    });

    it("lays the record beside its Details rail, with the status on top, the actions at its foot and where it sits in the list", async () => {
      vi.mocked(mailboxApi.getMailbox).mockResolvedValue(CONNECTED_MAILBOX);
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const record = await screen.findByRole("region", { name: "Executive record" });
      const recordBar = screen.getByRole("group", { name: "Record steps" });
      expect(await within(recordBar).findByText("1 of 2")).toBeInTheDocument();
      await userEvent.keyboard("j");
      expect(await within(recordBar).findByText("2 of 2")).toBeInTheDocument();
      await userEvent.keyboard("k");
      expect(await within(recordBar).findByText("1 of 2")).toBeInTheDocument();

      const details = within(record).getByRole("complementary", { name: "Details" });
      for (const block of ["Status", "Next action", "Contact", "Process", "Record"]) {
        expect(within(details).getByRole("region", { name: block })).toBeInTheDocument();
      }
      expect(within(details).getByRole("switch", { name: "Client visible" })).toBeInTheDocument();

      const actions = within(details).getByRole("group", { name: "Actions" });
      // Yasmin has no address on record, so Write email is held and says why.
      expect(within(actions).getByRole("button", { name: "Write email" })).toBeDisabled();
      expect(within(actions).getByRole("button", { name: "Write email" }).parentElement).toHaveAttribute(
        "title",
        "No email address yet",
      );
      expect(within(actions).getByRole("button", { name: "Add note" })).toBeEnabled();
      expect(within(actions).getByRole("button", { name: "Log" })).toBeInTheDocument();
      expect(within(details).getAllByRole("button", { name: "More actions" })).toHaveLength(1);

      await userEvent.click(within(actions).getByRole("button", { name: "Log" }));
      expect(await screen.findByRole("menuitem", { name: "Log call" })).toBeInTheDocument();
    });

    it("opens Add to position from the rail's Process, beside where else they are", async () => {
      vi.mocked(poolApi.getPerson).mockResolvedValue(yasminOn([]));
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const record = await screen.findByRole("region", { name: "Executive record" });
      const details = within(record).getByRole("complementary", { name: "Details" });
      const process = within(details).getByRole("region", { name: "Process" });
      expect(await within(process).findByText("No other position yet")).toBeInTheDocument();
      await userEvent.click(within(process).getByRole("button", { name: "Add to position" }));

      expect(await screen.findByRole("dialog", { name: `Add ${yasmin.fullName} to a position` })).toBeInTheDocument();
    });

    it("adds the executive to another position from More actions, and lists it under Also on", async () => {
      const bd = { ...project, id: "p2", positionTitle: "Business development" } as Project;
      vi.mocked(projectsApi.projects).mockResolvedValue([project, bd]);
      vi.mocked(poolApi.getPerson)
        .mockResolvedValueOnce(yasminOn([mappedOn(project)]))
        .mockResolvedValue(yasminOn([mappedOn(project), mappedOn(bd)]));
      vi.mocked(poolApi.addToPosition).mockResolvedValue({ added: 1, alreadyIn: 0, suppressed: 0, restricted: 0 });
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const record = await screen.findByRole("region", { name: "Executive record" });
      const details = within(record).getByRole("complementary", { name: "Details" });
      expect(await within(details).findByText("No other position yet")).toBeInTheDocument();
      const actions = within(details).getByRole("group", { name: "Actions" });
      await userEvent.click(within(actions).getByRole("button", { name: "More actions" }));
      await userEvent.click(await screen.findByRole("menuitem", { name: "Add to position" }));

      const dialog = await screen.findByRole("dialog", { name: `Add ${yasmin.fullName} to a position` });
      expect(await within(dialog).findByRole("radio", { name: /CFO/ })).toHaveTextContent("Already in it");
      await userEvent.click(within(dialog).getByRole("radio", { name: /Business development/ }));
      await userEvent.click(within(dialog).getByRole("button", { name: "Add 1 person" }));

      expect(poolApi.addToPosition).toHaveBeenCalledWith("p2", [yasmin.personId]);
      expect(await within(details).findByRole("link", { name: "Business development" })).toBeInTheDocument();
      expect(within(details).queryByText("No other position yet")).not.toBeInTheDocument();
    });

    it("gives a client seat the rail's contacts and record, and none of the writes or other positions", async () => {
      const authApi = await import("../../auth/api/authApi");
      vi.mocked(authApi.me).mockResolvedValue(representative);
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const record = await screen.findByRole("region", { name: "Executive record" });
      const details = await within(record).findByRole("complementary", { name: "Details" });
      expect(within(details).getByRole("region", { name: "Contact" })).toBeInTheDocument();
      expect(within(details).getByRole("region", { name: "Record" })).toBeInTheDocument();
      expect(within(details).queryByRole("region", { name: "Next action" })).not.toBeInTheDocument();
      expect(within(details).queryByRole("region", { name: "Process" })).not.toBeInTheDocument();
      expect(within(record).queryByRole("group", { name: "Actions" })).not.toBeInTheDocument();
      expect(screen.queryByRole("button", { name: "Add to position" })).not.toBeInTheDocument();
      expect(poolApi.getPerson).not.toHaveBeenCalled();
      expect(within(record).queryByRole("button", { name: "Close" })).not.toBeInTheDocument();
    });

    it("hides the list until it is asked back", async () => {
      render(stageTree("universe", project, `?candidate=${yasmin.id}&record=page`));

      await screen.findByRole("navigation", { name: "In universe executives" });
      const recordBar = screen.getByRole("group", { name: "Record steps" });
      await userEvent.click(await within(recordBar).findByRole("button", { name: "Hide list" }));
      expect(screen.getByRole("navigation", { name: "In universe executives" })).not.toHaveClass("lg:flex");
      expect(localStorage.getItem("uncava.recordListHidden")).toBe("1");

      await userEvent.click(screen.getByRole("button", { name: "List" }));
      expect(screen.getByRole("navigation", { name: "In universe executives" })).toHaveClass("lg:flex");
      expect(localStorage.getItem("uncava.recordListHidden")).toBe("0");
    });

    it("says so when the stage has no executives yet", async () => {
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async () => peopleOf([]));
      render(stageTree("universe", project, "?view=executives"));

      expect(await screen.findByText("No executives on In universe yet.")).toBeInTheDocument();
      expect(screen.queryByRole("region", { name: "Executive record" })).not.toBeInTheDocument();
    });

    it("never lets the page's own panes reach past it, so the page itself does not scroll", async () => {
      render(stageTree("universe", project, `?view=executives&candidate=${yasmin.id}`));

      const list = await screen.findByRole("navigation", { name: "In universe executives" });
      // Each row's status label is positioned out of sight: the list scroller must be what holds it, and the page
      // must clip whatever else is positioned, or the shell's own scroller grows past the screen.
      expect(within(list).getByRole("list")).toHaveClass("relative", "overflow-y-auto");
      expect(list.parentElement).toHaveClass("overflow-hidden");
    });

    it("narrows the list from the toolbar's search", async () => {
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(
          scope.unmapped
            ? []
            : [yasmin, omar].filter((person) => person.fullName.toLowerCase().includes(scope.search ?? "")),
        ),
      );
      render(stageTree("universe", project, `?candidate=${yasmin.id}&view=executives`));

      const list = await screen.findByRole("navigation", { name: "In universe executives" });
      await within(list).findByRole("button", { name: /Omar Saleh/ });
      await userEvent.type(screen.getByRole("searchbox", { name: /^Search companies/ }), "omar");
      await waitFor(() =>
        expect(within(list).queryByRole("button", { name: /Yasmin El-Sayed/ })).not.toBeInTheDocument(),
      );
      expect(within(list).getByRole("button", { name: /Omar Saleh/ })).toBeInTheDocument();
    });
  });

  it("opens an existing executive as a profile, and edits behind a second step", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    renderStage();

    // The name's own button, not a row action that also names her.
    await userEvent.click(
      await screen.findByRole("button", {
        name: (name) => /Yasmin El-Sayed/i.test(name) && !name.includes(":") && !name.startsWith("Remove"),
      }),
    );

    const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
    expect(within(drawer).getByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    expect(within(drawer).queryByLabelText(/Full name/i)).not.toBeInTheDocument();

    await userEvent.click(within(drawer).getByRole("button", { name: /Edit details/i }));
    expect(within(drawer).getByLabelText(/Full name/i)).toHaveValue("Yasmin El-Sayed");
    expect(within(drawer).getByLabelText(/^Title$/i)).toHaveValue("VP Finance");
  });

  it("shows executives whose employer is not in the universe after the companies", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [unlistedExec] : []),
    );
    renderStage();

    expect(await screen.findByText("Wei Ling Tan")).toBeInTheDocument();
    // The row says where they work and that it is not a company this screen can act on.
    expect(screen.getByText("An Unlisted Holding")).toBeInTheDocument();
    expect(screen.getByText(/Not in universe/i)).toBeInTheDocument();
  });

  /** The unmapped read as the server answers it: a name filter narrows it like any other list. */
  const unmappedByName = async (_project: string, scope: candidatesApi.CandidateQuery) => {
    if (!scope.unmapped) return peopleOf([]);
    const name = scope.query?.toLowerCase() ?? "";
    return peopleOf(unlistedExec.fullName.toLowerCase().includes(name) ? [unlistedExec] : []);
  };

  it("drops an employer-less executive from a search that does not name them", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(unmappedByName);
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    expect(await screen.findByText("Wei Ling Tan")).toBeInTheDocument();

    await userEvent.click(within(grid).getByRole("button", { name: "Executive column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by executive name" }), "Alok");

    await waitFor(() => expect(screen.queryByText("Wei Ling Tan")).not.toBeInTheDocument());
  });

  it("finds an employer-less executive by name, asking the server rather than the arrived page", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(unmappedByName);
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findByText("Wei Ling Tan");

    await userEvent.click(within(grid).getByRole("button", { name: "Executive column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by executive name" }), "Wei");

    await waitFor(() =>
      expect(candidatesApi.getCandidates).toHaveBeenCalledWith(
        "p1",
        { unmapped: true, query: "Wei", search: "", triageStatus: "inUniverse" },
        expect.anything(),
      ),
    );
    expect(screen.getByText("Wei Ling Tan")).toBeInTheDocument();
  });

  it("hides the employer-less executives outright when the company filter is used", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(unmappedByName);
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findByText("Wei Ling Tan");

    await userEvent.click(within(grid).getByRole("button", { name: "Company column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by company name" }), "ACWA");

    await waitFor(() => expect(screen.queryByText("Wei Ling Tan")).not.toBeInTheDocument());
    expect(within(grid).getByText("ACWA Power")).toBeInTheDocument();
  });

  it("keeps them when the company filter holds nothing but whitespace", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(unmappedByName);
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findByText("Wei Ling Tan");

    await userEvent.click(within(grid).getByRole("button", { name: "Company column menu" }));
    await userEvent.type(screen.getByRole("textbox", { name: "Filter by company name" }), "  ");

    // The server trims it to no filter at all and answers the same companies; the grid must agree.
    await waitFor(() => expect(screen.getByText("Wei Ling Tan")).toBeInTheDocument());
  });

  it("narrows the employer-less executives by the Status filter too", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(
        scope.unmapped ? [unlistedExec] : [yasmin, { ...yasmin, id: "c2", status: "contacted" }],
      ),
    );
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await screen.findByText("Wei Ling Tan");

    await userEvent.click(within(grid).getByRole("button", { name: "Status column menu" }));
    await userEvent.click(screen.getByRole("checkbox", { name: "Contacted" }));

    await waitFor(() => expect(screen.queryByText("Wei Ling Tan")).not.toBeInTheDocument());
  });

  it("lets an executive with no company in the universe be removed from the row", async () => {
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [unlistedExec] : []),
    );
    vi.mocked(candidatesApi.deleteCandidate).mockResolvedValue(undefined);
    renderStage();

    await screen.findByText("Wei Ling Tan");
    // No company to act on, so the line's moves and removal are the person's own.
    expect(screen.getByRole("button", { name: "Shortlist: Wei Ling Tan" })).toBeInTheDocument();
    await userEvent.click(
      screen.getByRole("button", { name: /Remove Wei Ling Tan from this mandate/i }),
    );

    const dialog = await screen.findByRole("dialog", { name: /Remove Wei Ling Tan/i });
    expect(candidatesApi.deleteCandidate).not.toHaveBeenCalled();
    await userEvent.click(within(dialog).getByRole("button", { name: /Remove from mandate/i }));
    await waitFor(() => expect(candidatesApi.deleteCandidate).toHaveBeenCalledWith("p1", "c9"));
  });

  it("says so when the stage ran past what one read can sort", async () => {
    vi.mocked(triageApi.getStageLines).mockImplementation(async (projectId, scope, signal) => ({
      ...(await linesFromFixtures(projectId, scope, signal)),
      truncated: true,
    }));
    renderStage();

    expect(await screen.findByText(/not every company or executive is listed/i)).toBeInTheDocument();
  });

  it("says nothing when the whole stage was sorted", async () => {
    renderStage();

    await screen.findByText("ACWA Power");
    expect(screen.queryByText(/not every company or executive is listed/i)).not.toBeInTheDocument();
  });

  it("opens a column's menu from its header and sorts the people by the executive's own name", async () => {
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });

    await userEvent.click(within(grid).getByRole("button", { name: "Executive column menu" }));
    await userEvent.click(screen.getByRole("button", { name: /Sort ascending/ }));

    await waitFor(() =>
      expect(vi.mocked(triageApi.getStageLines).mock.calls.at(-1)?.[1].sort).toEqual({
        field: "executive",
        direction: "asc",
      }),
    );
    await userEvent.click(within(grid).getByRole("button", { name: "Executive column menu" }));
    expect(screen.getByRole("button", { name: /Sort ascending/ })).toHaveAttribute("aria-current", "true");
  });

  it("hides a built-in column from its header menu", async () => {
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });

    await userEvent.click(within(grid).getByRole("button", { name: "Sector column menu" }));
    await userEvent.click(screen.getByRole("button", { name: "Hide column" }));

    await waitFor(() =>
      expect(within(grid).queryByRole("button", { name: "Sector column menu" })).not.toBeInTheDocument(),
    );
  });

  it("deletes a mandate's own column from its header menu with an Undo, and offers no delete on a built-in one", async () => {
    vi.mocked(customColumnsApi.getCustomColumns).mockResolvedValue({ columns: [ethnicity] });
    vi.mocked(customColumnsApi.deleteCustomColumn).mockResolvedValue(undefined);
    renderStage();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });

    await userEvent.click(within(grid).getByRole("button", { name: "Sector column menu" }));
    expect(screen.queryByRole("button", { name: "Delete column" })).not.toBeInTheDocument();

    await userEvent.click(await within(grid).findByRole("button", { name: "Ethnicity column menu" }));
    await userEvent.click(screen.getByRole("button", { name: "Delete column" }));

    await waitFor(() => expect(customColumnsApi.deleteCustomColumn).toHaveBeenCalledWith("p1", "cc1"));

    vi.mocked(customColumnsApi.defineCustomColumn).mockResolvedValue(ethnicity);
    await userEvent.click(await screen.findByRole("button", { name: "Undo" }));
    await waitFor(() =>
      expect(customColumnsApi.defineCustomColumn).toHaveBeenCalledWith("p1", {
        target: "candidate",
        label: "Ethnicity",
        dataType: "text",
      }),
    );
  });

  it("opens a company as a read-only panel from its name", async () => {
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));

    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    expect(within(panel).getByRole("heading", { name: "ACWA Power" })).toBeInTheDocument();
    // The header's meta line: sector, city and country, as the mockup's panel carries them.
    expect(within(panel).getByText(/oil & energy · Riyadh · Saudi Arabia/)).toBeInTheDocument();
    expect(within(panel).queryByLabelText(/Company name/i)).not.toBeInTheDocument();
  });

  describe("Back", () => {
    const omar: Candidate = { ...yasmin, id: "c2", fullName: "Omar Saleh" };
    const address = () => screen.getByRole("status", { name: "Address" });

    it("closes a company's panel opened as a step, landing on the grid", async () => {
      render(stageTree("universe", project, "", true));

      await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
      expect(await screen.findByRole("dialog", { name: /ACWA Power/i })).toBeInTheDocument();
      expect(address()).toHaveTextContent(/^\?company=u1$/);

      await userEvent.click(screen.getByRole("button", { name: "Browser back" }));
      await waitFor(() => expect(screen.queryByRole("dialog", { name: /ACWA Power/i })).not.toBeInTheDocument());
      expect(address()).toBeEmptyDOMElement();
    });

    it("reopens the company panel a link names, and drops one the stage does not list", async () => {
      const { unmount } = render(stageTree("universe", project, "?company=u1", true));
      expect(await screen.findByRole("dialog", { name: /ACWA Power/i })).toBeInTheDocument();
      unmount();

      render(stageTree("universe", project, "?company=gone", true));
      expect((await screen.findAllByText("ACWA Power")).length).toBeGreaterThan(0);
      await waitFor(() => expect(address()).toBeEmptyDOMElement());
      expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    });

    it("steps along the executives in place, so one Back from the drawer lands on the grid", async () => {
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(scope.unmapped ? [] : [yasmin, omar]),
      );
      vi.mocked(candidatesApi.getCandidate).mockImplementation(async (_project, id) => (id === omar.id ? omar : yasmin));
      render(stageTree("universe", project, "", true));

      await userEvent.click(
        await screen.findByRole("button", {
          name: (name) => /Yasmin El-Sayed/i.test(name) && !name.includes(":") && !name.startsWith("Remove"),
        }),
      );
      const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
      expect(address()).toHaveTextContent(/^\?candidate=c1$/);
      await userEvent.click(within(drawer).getByRole("button", { name: "Next executive" }));
      expect(await screen.findByRole("dialog", { name: /Omar Saleh/i })).toBeInTheDocument();
      expect(address()).toHaveTextContent(/^\?candidate=c2$/);

      await userEvent.click(screen.getByRole("button", { name: "Browser back" }));
      await waitFor(() => expect(screen.queryByRole("dialog", { name: /Omar Saleh/i })).not.toBeInTheDocument());
      expect(address()).toBeEmptyDOMElement();
    });

    it("returns from a view switch to the view left, past the Executives view's own first pick", async () => {
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(scope.unmapped ? [] : [yasmin, omar]),
      );
      vi.mocked(candidatesApi.getCandidate).mockImplementation(async (_project, id) => (id === omar.id ? omar : yasmin));
      render(stageTree("universe", project, "", true));

      await userEvent.click(await screen.findByRole("radio", { name: "Executives" }));
      const record = await screen.findByRole("region", { name: "Executive record" });
      expect(await within(record).findByRole("heading", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
      expect(address()).toHaveTextContent("candidate=c1");

      await userEvent.click(screen.getByRole("button", { name: "Browser back" }));
      expect(await screen.findByRole("table", { name: /In universe companies/i })).toBeInTheDocument();
      expect(address()).toHaveTextContent(/^\?view=table$/);
    });

    it("keeps the page a return names, and the toolbar's search, which starts again from the first page", async () => {
      vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ totalCount: 60 }));
      render(stageTree("universe", project, "?page=2", true));

      expect((await screen.findAllByText("ACWA Power")).length).toBeGreaterThan(0);
      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[2]).toBe(1);
      expect(address()).toHaveTextContent(/^\?page=2$/);

      await userEvent.type(screen.getByRole("searchbox", { name: /^Search companies/ }), "risk");
      await waitFor(() => expect(address()).toHaveTextContent(/^\?q=risk$/));
      await waitFor(() => expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[2]).toBe(0));
    });
  });

  it("maps an executive from the company panel itself, whichever view opened it", async () => {
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    await userEvent.click(within(panel).getByRole("button", { name: /Add an executive at ACWA Power/i }));

    // One panel at a time: the company's gives way to the form, already carrying the employer, so
    // the mapping cannot disagree with the company the reader came from.
    const form = await screen.findByRole("dialog", { name: /Add executive/i });
    expect(within(form).getByLabelText(/^Employer$/i)).toHaveValue("ACWA Power");
    expect(screen.queryByRole("dialog", { name: /^ACWA Power$/ })).not.toBeInTheDocument();
  });

  it("disables the company panel's own No executive found button while its write is in flight", async () => {
    let resolveMarkNoExecutiveFound: ((value: TriageCompany) => void) | undefined;
    vi.mocked(triageApi.updateTriageCompany).mockImplementation(
      () => new Promise((resolve) => { resolveMarkNoExecutiveFound = resolve; }),
    );
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    const markButton = within(panel).getByRole("button", { name: /Mark ACWA Power as no executive found/i });
    expect(markButton).not.toBeDisabled();

    await userEvent.click(markButton);
    expect(markButton).toBeDisabled();

    resolveMarkNoExecutiveFound?.({ ...acwa, noExecutiveFound: true });
    await waitFor(() => expect(markButton).not.toBeDisabled());
  });

  it("offers no Edit on a company taken from the market, but still takes a note", async () => {
    vi.mocked(companyNotesApi.writeCompanyNote).mockResolvedValue(companyNote("Adjacent"));
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });

    // Its fields are the export's snapshot, refreshed by the export — rewriting them would make the
    // Source badge a claim the figures no longer support.
    expect(within(panel).queryByRole("button", { name: /Edit ACWA Power/i })).not.toBeInTheDocument();
    expect(within(panel).getByText(/come from the market export/i)).toBeInTheDocument();

    // Notes are the mandate's own remarks, so they are the team's on every company including this one.
    await userEvent.click(within(panel).getByRole("tab", { name: /Notes/ }));
    await typeInto(await within(panel).findByRole("textbox", { name: "New note" }), "Adjacent");
    await userEvent.click(within(panel).getByRole("button", { name: "Save note" }));

    await waitFor(() =>
      expect(companyNotesApi.writeCompanyNote).toHaveBeenCalledWith("p1", "u1", {
        kind: "general",
        body: "Adjacent",
        format: "markdown",
      }),
    );
  });

  it("keeps a half-typed company note through a look at the overview", async () => {
    vi.mocked(companyNotesApi.getCompanyNotes).mockResolvedValue([]);
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });
    await userEvent.click(within(panel).getByRole("tab", { name: /Notes/ }));
    expect(await within(panel).findByText(/Hiring managers never see notes/)).toBeInTheDocument();
    await typeInto(await within(panel).findByRole("textbox", { name: "New note" }), "Half a thought");

    await userEvent.click(within(panel).getByRole("tab", { name: /Overview/ }));
    await userEvent.click(within(panel).getByRole("tab", { name: /Notes/ }));

    expect(within(panel).getByRole("textbox", { name: "New note" })).toHaveTextContent("Half a thought");
  });

  it("edits a hand-typed company behind the Edit button", async () => {
    const gulf = { ...acwa, id: "u2", apolloAccountId: null, source: "manual" as const,
      companyName: "Gulf Industrial" };
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ companies: [gulf] }));
    vi.mocked(triageApi.editTriageCompany).mockResolvedValue({ ...gulf, numEmployees: 2400 });
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open Gulf Industrial/i }));
    const panel = await screen.findByRole("dialog", { name: /Gulf Industrial/i });
    await userEvent.click(within(panel).getByRole("button", { name: /Edit Gulf Industrial/i }));

    await userEvent.clear(within(panel).getByLabelText(/^Employees$/i));
    await userEvent.type(within(panel).getByLabelText(/^Employees$/i), "2400");
    await userEvent.click(within(panel).getByRole("button", { name: /Save changes/i }));

    await waitFor(() =>
      expect(triageApi.editTriageCompany).toHaveBeenCalledWith(
        "p1",
        "u2",
        expect.objectContaining({ companyName: "Gulf Industrial", numEmployees: 2400 }),
      ),
    );
  });

  it("edits a company twice without the second save writing back what the first one changed", async () => {
    const gulf = { ...acwa, id: "u2", apolloAccountId: null, source: "manual" as const,
      companyName: "Gulf Industrial", numEmployees: 400, addedByUserId: "u-alok", addedByName: "Alok Kumar" };
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ companies: [gulf] }));
    // A write answers none of the staff reads' fields.
    vi.mocked(triageApi.editTriageCompany).mockResolvedValueOnce({ ...gulf, numEmployees: 2400, addedByUserId: null, addedByName: null });
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open Gulf Industrial/i }));
    const panel = await screen.findByRole("dialog", { name: /Gulf Industrial/i });
    await userEvent.click(within(panel).getByRole("button", { name: /Edit Gulf Industrial/i }));
    await userEvent.clear(within(panel).getByLabelText(/^Employees$/i));
    await userEvent.type(within(panel).getByLabelText(/^Employees$/i), "2400");
    await userEvent.click(within(panel).getByRole("button", { name: /Save changes/i }));
    await waitFor(() => expect(triageApi.editTriageCompany).toHaveBeenCalledTimes(1));

    vi.mocked(triageApi.editTriageCompany).mockResolvedValueOnce({ ...gulf, numEmployees: 2400, website: "https://gulf.example" });
    await userEvent.click(await within(panel).findByRole("button", { name: /Edit Gulf Industrial/i }));
    expect(within(panel).getByLabelText(/^Employees$/i)).toHaveValue("2400");
    await userEvent.type(within(panel).getByLabelText(/^Website$/i), "gulf.example");
    await userEvent.click(within(panel).getByRole("button", { name: /Save changes/i }));

    await waitFor(() => expect(triageApi.editTriageCompany).toHaveBeenCalledTimes(2));
    expect(vi.mocked(triageApi.editTriageCompany).mock.calls[1][2]).toEqual(
      expect.objectContaining({ numEmployees: 2400, website: "gulf.example" }),
    );
    expect(within(panel).getByText(/Alok Kumar/)).toBeInTheDocument();
  });

  it("gives a client representative the company panel and none of its controls", async () => {
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(representative);
    const gulf = { ...acwa, apolloAccountId: null, source: "manual" as const };
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf({ companies: [gulf] }));
    renderStage();

    await userEvent.click(await screen.findByRole("button", { name: /Open ACWA Power/i }));
    const panel = await screen.findByRole("dialog", { name: /ACWA Power/i });

    // Hand-typed, so a colleague would get Edit here — WORK_VIEW does not.
    expect(within(panel).queryByRole("button", { name: /Edit ACWA Power/i })).not.toBeInTheDocument();
    expect(within(panel).queryByRole("button", { name: /^Save$/i })).not.toBeInTheDocument();
    expect(within(panel).queryByRole("button", { name: /^Remove$/i })).not.toBeInTheDocument();
    expect(within(panel).queryByRole("button", { name: /Add an executive/i })).not.toBeInTheDocument();
  });

  it("gives a client representative the executive columns and none of the writes", async () => {
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(representative);
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    renderStage();

    // WORK_VIEW covers the people as well as the companies — a mandate a client can follow.
    expect(await screen.findByText("Yasmin El-Sayed")).toBeInTheDocument();
    expect(screen.getByText("Engaged")).toBeInTheDocument();
    await waitFor(() =>
      expect(screen.queryByRole("button", { name: /Add an executive at ACWA Power/i })).not.toBeInTheDocument(),
    );
    expect(screen.queryByRole("button", { name: /^Create/ })).not.toBeInTheDocument();
  });

  it("renders a mandate's own columns as grid columns, with the values on the rows", async () => {
    // The whole point of the feature from the user's side: a column nobody wrote into this codebase
    // reads as an ordinary column, because it is one.
    vi.mocked(customColumnsApi.getCustomColumns).mockResolvedValue({ columns: [ethnicity] });
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [{ ...yasmin, customFields: { ethnicity: "Lebanese" } }]),
    );
    renderStage();

    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    expect(await within(grid).findByText("Ethnicity")).toBeInTheDocument();
    expect(await within(grid).findByText("Lebanese")).toBeInTheDocument();
  });

  it("does not render a column the mandate has hidden", async () => {
    vi.mocked(customColumnsApi.getCustomColumns).mockResolvedValue({
      columns: [{ ...ethnicity, hidden: true }],
    });
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [{ ...yasmin, customFields: { ethnicity: "Lebanese" } }]),
    );
    renderStage();

    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    // Awaited on a positive first: asserting absence before the query settles proves nothing.
    expect(await within(grid).findByText("Yasmin El-Sayed")).toBeInTheDocument();
    expect(within(grid).queryByText("Ethnicity")).not.toBeInTheDocument();
    expect(within(grid).queryByText("Lebanese")).not.toBeInTheDocument();
  });

  it("offers Import and Columns to a colleague under Advanced", async () => {
    renderStage();
    await screen.findByText("ACWA Power");
    await openAdvanced();
    expect(screen.getByRole("menuitem", { name: /^Import spreadsheet/ })).toBeInTheDocument();
    expect(screen.getByRole("menuitem", { name: /^Manage custom columns/ })).toBeInTheDocument();
    expect(screen.getByRole("menuitem", { name: /^Show \/ hide columns/ })).toBeInTheDocument();
  });

  it("offers Import only on the universe, where an imported company lands", async () => {
    // The importer captures at `inUniverse` and an update never moves a stage, so the item on
    // Shortlisted or Declined would write rows onto a page the user is not looking at.
    renderStage("shortlisted");
    await screen.findByText("ACWA Power");
    await openAdvanced();

    expect(screen.getByRole("menuitem", { name: /^Manage custom columns/ })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /^Import/ })).not.toBeInTheDocument();
  });

  it("keeps Import and Manage columns away from a client representative, who may still hide columns", async () => {
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(representative);
    renderStage();

    expect(await screen.findByText("ACWA Power")).toBeInTheDocument();
    await openAdvanced();
    expect(screen.queryByRole("menuitem", { name: /^Import/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: /^Manage custom columns/ })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("menuitem", { name: /^Show \/ hide columns/ }));
    expect(screen.getByRole("button", { name: /Reset to default/ })).toBeInTheDocument();
  });

  it("edits a mandate's own column as a section of its own, over the stored profile", async () => {
    // The custom values ride on the same replace every section posts, so the row is never
    // half-saved and the built-in fields around them are said again unchanged.
    vi.mocked(customColumnsApi.getCustomColumns).mockResolvedValue({ columns: [ethnicity] });
    vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
      peopleOf(scope.unmapped ? [] : [yasmin]),
    );
    vi.mocked(candidatesApi.updateCandidate).mockResolvedValue(yasmin);
    renderStage();

    await userEvent.click(await screen.findByText("Yasmin El-Sayed"));
    const drawer = await screen.findByRole("dialog", { name: /Yasmin El-Sayed/i });
    await userEvent.click(within(drawer).getByRole("button", { name: /Edit your columns/i }));

    await userEvent.type(await within(drawer).findByLabelText("Ethnicity"), "Lebanese");
    await userEvent.click(within(drawer).getByRole("button", { name: /^Save$/i }));

    await waitFor(() =>
      expect(candidatesApi.updateCandidate).toHaveBeenCalledWith(
        "p1",
        "c1",
        expect.objectContaining({
          fullName: "Yasmin El-Sayed",
          customFields: { ethnicity: "Lebanese" },
        }),
      ),
    );
  });

  describe("map view", () => {
    const mapEnabled = { enabled: true, publicToken: "pk.test" };

    it("offers the Map and the Pipeline on the universe only, where another stage reads Table | Executives", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      renderStage("shortlisted");
      await screen.findByText("ACWA Power");
      const views = screen.getByRole("radiogroup", { name: "View" });
      expect(within(views).getByRole("radio", { name: "Table" })).toBeInTheDocument();
      expect(within(views).getByRole("radio", { name: "Executives" })).toBeInTheDocument();
      expect(within(views).queryByRole("radio", { name: "Map" })).not.toBeInTheDocument();
      expect(within(views).queryByRole("radio", { name: "Pipeline" })).not.toBeInTheDocument();
    });

    it("draws the view switch first in the toolbar, before the search", async () => {
      renderStage();

      const views = await screen.findByRole("radiogroup", { name: "View" });
      const search = screen.getByRole("searchbox", { name: /^Search companies/ });
      expect(views.compareDocumentPosition(search) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it("keeps the grid when the deployment has no map", async () => {
      renderStage();
      await screen.findByText("ACWA Power");
      expect(await screen.findByRole("radio", { name: "Pipeline" })).toBeInTheDocument();
      expect(screen.queryByRole("radio", { name: "Map" })).not.toBeInTheDocument();
      expect(talentMapApi.getTalentMap).not.toHaveBeenCalled();
    });

    it("reads the whole stage as points, opens the same company panel from the panel, and remembers the choice", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      const { unmount } = renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Map" }));
      await waitFor(() => expect(talentMapApi.getTalentMap).toHaveBeenCalledWith("p1", "inUniverse", "", expect.anything()));
      const tree = await screen.findByRole("tree", { name: "Mapping" });
      expect(within(tree).getByRole("treeitem", { name: /Saudi Arabia/ })).toBeInTheDocument();
      // The grid's own reads stop while the globe is showing — the map reads the stage itself.
      expect(screen.queryByRole("table", { name: /In universe companies/i })).not.toBeInTheDocument();

      await userEvent.click(within(tree).getByRole("button", { name: "Open ACWA Power" }));
      expect(await screen.findByRole("dialog", { name: "ACWA Power" })).toBeInTheDocument();
      unmount();

      // Remembered per mandate: the next visit opens on the globe.
      renderStage();
      expect(await screen.findByRole("tree", { name: "Mapping" })).toBeInTheDocument();
      expect(screen.getByRole("radio", { name: "Map" })).toHaveAttribute("aria-checked", "true");
    });

    it("clears the ticks when the switch moves to another reading", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      // Ticking is offered beside Find executives.
      vi.mocked(sourcingApi.getSourcingConfig).mockResolvedValue({ ...SOURCING_OFF, enabled: true });
      renderStage();
      await userEvent.click(await screen.findByRole("checkbox", { name: "Select ACWA Power" }));
      const views = () => within(screen.getByRole("radiogroup", { name: "View" }));

      await userEvent.click(await views().findByRole("radio", { name: "Map" }));
      expect(await screen.findByRole("tree", { name: "Mapping" })).toBeInTheDocument();
      await userEvent.click(views().getByRole("radio", { name: "Table" }));

      // A tick made on one reading of the stage does not ride into another.
      expect(await screen.findByRole("checkbox", { name: "Select ACWA Power" })).not.toBeChecked();
    });

    it("opens a view a link only names, a notification's, without remembering it", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      localStorage.setItem("lm.companies.map.p1", JSON.stringify({ view: "map" }));
      const { unmount } = render(stageTree("universe", project, "?view=table"));
      await screen.findByText("ACWA Power");
      await waitFor(() => expect(talentMapApi.getTalentMapConfig).toHaveBeenCalled());
      unmount();

      renderStage();
      expect(await screen.findByRole("tree", { name: "Mapping" })).toBeInTheDocument();
    });

    it("leaves In universe's remembered view alone when another stage's address names one", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      localStorage.setItem("lm.companies.map.p1", JSON.stringify({ view: "map" }));
      const { unmount } = render(stageTree("shortlisted", project, "?view=table"));
      await screen.findByText("ACWA Power");
      await waitFor(() => expect(talentMapApi.getTalentMapConfig).toHaveBeenCalled());
      unmount();

      renderStage();
      expect(await screen.findByRole("tree", { name: "Mapping" })).toBeInTheDocument();
    });

    it("polls the points alone while places are still resolving, and folds them into the map it has", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      vi.mocked(talentMapApi.getTalentMap).mockResolvedValue({ ...mapPageOf(), locations: {}, geocodingPending: 1 });
      vi.mocked(talentMapApi.getTalentMapLocations).mockResolvedValue({
        locations: { u1: { latitude: 24.7, longitude: 46.7, precision: "CITY", placeLabel: "Riyadh, Saudi Arabia", country: "Saudi Arabia", countryCode: "SA" } },
        geocodingPending: 0,
      });
      renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Map" }));
      await screen.findByRole("tree", { name: "Mapping" });

      // The poll's answer lands in the map's own page: the pin appears and the notice goes.
      await waitFor(() => expect(screen.getByRole("button", { name: "pin: ACWA Power" })).toBeInTheDocument());
      expect(screen.queryByText(/Locating/)).not.toBeInTheDocument();
      expect(talentMapApi.getTalentMapLocations).toHaveBeenCalledWith("p1", "inUniverse", "", expect.anything());
      // The whole stage was read once; the rest was points.
      expect(vi.mocked(talentMapApi.getTalentMap)).toHaveBeenCalledTimes(1);
    });

    it("opens an executive's profile from a pin", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      renderStage();
      await userEvent.click(await screen.findByRole("radio", { name: "Map" }));

      await userEvent.click(await screen.findByRole("button", { name: "pin: Yasmin El-Sayed" }));
      await userEvent.click(screen.getByRole("button", { name: "Open Yasmin El-Sayed" }));
      expect(await screen.findByRole("dialog", { name: "Yasmin El-Sayed" })).toBeInTheDocument();
    });
  });
  describe("one toolbar for every view", () => {
    const mapEnabled = { enabled: true, publicToken: "pk.test" };

    it("reads In universe as its executives' pipeline, searched the same way, with only what the board can use", async () => {
      vi.mocked(pipelineApi.getPipeline).mockResolvedValue(
        aPipelinePage([aPipelineRow({ candidateId: "c7", fullName: "Rania Khoury", status: "contacted" })]),
      );
      renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Pipeline" }));
      expect(await screen.findByText("Rania Khoury")).toBeInTheDocument();
      expect(screen.queryByRole("table", { name: /In universe companies/i })).not.toBeInTheDocument();

      await userEvent.type(screen.getByRole("searchbox", { name: "Search companies, executives, notes…" }), "treasury");
      await waitFor(() =>
        expect(pipelineApi.getPipeline).toHaveBeenLastCalledWith(
          "p1", { q: "treasury", pipelineStage: "" }, expect.anything()),
      );

      // The board takes only the outreach pair: Find executives, Advanced and Create are the grid's.
      expect(screen.queryByRole("button", { name: /Find executives/ })).not.toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /^Advanced/ })).not.toBeInTheDocument();
      expect(screen.queryByRole("button", { name: /^Create/ })).not.toBeInTheDocument();
    });

    it("greys the board's Add to sequence until an executive is ticked", async () => {
      vi.mocked(mailboxApi.getMailbox).mockResolvedValue(CONNECTED_MAILBOX);
      render(stageTree("universe", project, "?view=pipeline"));

      const toolbarSequence = await screen.findByRole("button", { name: "Add to sequence" });
      expect(toolbarSequence).toHaveAttribute("aria-disabled", "true");
      expect(toolbarSequence).toHaveAttribute("title", "Tick executives on the board first");
      expect(screen.queryByRole("button", { name: "Send email" })).not.toBeInTheDocument();
    });

    it("holds Add to sequence greyed until an executive is ticked, and counts them on the button", async () => {
      vi.mocked(mailboxApi.getMailbox).mockResolvedValue(CONNECTED_MAILBOX);
      vi.mocked(candidatesApi.getCandidates).mockResolvedValue(peopleOf([yasmin]));
      renderStage();

      const toolbarSequence = await screen.findByRole("button", { name: "Add to sequence" });
      expect(toolbarSequence).toHaveAttribute("aria-disabled", "true");
      expect(toolbarSequence).toHaveAttribute("title", "Tick executives first");

      await userEvent.click(await screen.findByRole("checkbox", { name: "Select Yasmin El-Sayed at ACWA Power" }));
      expect(toolbarSequence).not.toHaveAttribute("aria-disabled");
      expect(toolbarSequence).toHaveTextContent("Add to sequence· 1");
      // The bar raised for the ticked line's company holds its stage changes; Add to sequence stays in the toolbar.
      expect(screen.getByRole("region", { name: "1 company selected" })).toBeInTheDocument();
      await userEvent.click(toolbarSequence);
      expect(await screen.findByRole("dialog", { name: "Add to sequence" })).toBeInTheDocument();
    });

    it("greys Add to sequence on the map, which ticks nothing", async () => {
      vi.mocked(mailboxApi.getMailbox).mockResolvedValue(CONNECTED_MAILBOX);
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Map" }));
      const toolbarSequence = await screen.findByRole("button", { name: "Add to sequence" });
      expect(toolbarSequence).toHaveAttribute("aria-disabled", "true");
      expect(toolbarSequence).toHaveAttribute("title", "Add to sequence from Table or Pipeline");
    });

    it("offers no Add to sequence where outreach is not set up", async () => {
      renderStage();

      await screen.findByText("ACWA Power");
      await waitFor(() => expect(mailboxApi.getMailbox).toHaveBeenCalled());
      expect(screen.queryByRole("button", { name: "Add to sequence" })).not.toBeInTheDocument();
      expect(screen.queryByRole("button", { name: "Send email" })).not.toBeInTheDocument();
    });

    it("opens the pipeline a notification links to, on the executive's drawer", async () => {
      vi.mocked(pipelineApi.getPipeline).mockResolvedValue(aPipelinePage([]));
      render(stageTree("universe", project, "?view=pipeline&candidate=c1"));

      expect(await screen.findByRole("radio", { name: "Pipeline" })).toHaveAttribute("aria-checked", "true");
      await waitFor(() => expect(pipelineApi.getPipeline).toHaveBeenCalled());
    });

    it("never offers a client seat the pipeline, whatever the link asks", async () => {
      const authApi = await import("../../auth/api/authApi");
      vi.mocked(authApi.me).mockResolvedValue(representative);
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      render(stageTree("universe", project, "?view=pipeline"));

      expect(await screen.findByRole("table", { name: /In universe companies/i })).toBeInTheDocument();
      expect(screen.queryByRole("radio", { name: "Pipeline" })).not.toBeInTheDocument();
      expect(screen.getByRole("searchbox", { name: "Search companies and executives…" })).toBeInTheDocument();
      expect(pipelineApi.getPipeline).not.toHaveBeenCalled();
    });

    it("searches the map on the server, and offers the map's own layers under Advanced", async () => {
      vi.mocked(talentMapApi.getTalentMapConfig).mockResolvedValue(mapEnabled);
      renderStage();

      await userEvent.click(await screen.findByRole("radio", { name: "Map" }));
      await userEvent.type(screen.getByRole("searchbox", { name: /^Search companies/ }), "acwa");
      await waitFor(() =>
        expect(talentMapApi.getTalentMap).toHaveBeenLastCalledWith("p1", "inUniverse", "acwa", expect.anything()),
      );

      await openAdvanced();
      expect(screen.getByRole("menuitemcheckbox", { name: /^Executives on the map/ })).toBeInTheDocument();
      expect(screen.getByRole("menuitemcheckbox", { name: /^Mapping panel/ })).toBeInTheDocument();
      expect(screen.queryByRole("menuitem", { name: /Add to sequence/ })).not.toBeInTheDocument();
    });

    it("sends the toolbar's search with the grid's own read and its people reads", async () => {
      renderStage();
      await screen.findByText("ACWA Power");

      await userEvent.type(screen.getByRole("searchbox", { name: /^Search companies/ }), "risk");
      await waitFor(() =>
        expect(candidatesApi.getCandidates).toHaveBeenCalledWith(
          "p1",
          { triageCompanyIds: ["u1"], query: "", search: "risk", triageStatus: "inUniverse" },
          expect.anything(),
        ),
      );
      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.at(-1)?.[7]).toBe("risk");
    });
  });

  it("polls for landed research only while the stream is down", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const capture: Candidate = {
        ...yasmin,
        id: "c7",
        fullName: "Faisal Khan",
        source: "extension",
        addedAt: new Date().toISOString(),
        enrichedAt: null,
      };
      vi.mocked(candidatesApi.getCandidates).mockImplementation(async (_project, scope) =>
        peopleOf(scope.unmapped ? [] : [capture]),
      );
      renderStage();
      await screen.findByText("Faisal Khan");

      // Nothing has greeted the stream, so the fallback poll is the only thing that would ever notice
      // the research landing on this row.
      const beforePolling = vi.mocked(triageApi.getTriageCompanies).mock.calls.length;
      await act(() => vi.advanceTimersByTimeAsync(9_000));
      const whilePolling = vi.mocked(triageApi.getTriageCompanies).mock.calls.length;
      expect(whilePolling).toBeGreaterThan(beforePolling);

      // The server greets every stream, and from then on it announces the same research within a
      // second — so a poll beside it is one whole page read per tick, on every open tab.
      act(() => streamListeners.forEach((emit) => emit({ name: "connected", data: "{}" })));
      await act(() => vi.advanceTimersByTimeAsync(9_000));

      expect(vi.mocked(triageApi.getTriageCompanies).mock.calls.length).toBe(whilePolling);
    } finally {
      vi.useRealTimers();
    }
  });
});

describe("TriageStagePage — full screen", () => {
  let fullscreenApi: ReturnType<typeof stubFullscreenApi>;

  beforeEach(async () => {
    vi.resetAllMocks();
    fullscreenApi = stubFullscreenApi();
    vi.mocked(restoreSession).mockResolvedValue("token");
    const authApi = await import("../../auth/api/authApi");
    vi.mocked(authApi.me).mockResolvedValue(lead);
    vi.mocked(triageApi.getTriageCompanies).mockResolvedValue(pageOf());
    vi.mocked(triageApi.getStageLines).mockImplementation(linesFromFixtures);
    vi.mocked(candidatesApi.getCandidates).mockResolvedValue(peopleOf([]));
    vi.mocked(poolApi.getPerson).mockRejectedValue(
      new ApiRequestError({ code: "FORBIDDEN", detail: "Forbidden", status: 403, correlationId: "x" }),
    );
    vi.mocked(customColumnsApi.getCustomColumns).mockResolvedValue({ columns: [] });
  });

  afterEach(() => fullscreenApi.restore());

  it.each(["universe", "shortlisted", "declined"])("is offered on %s", async (slug) => {
    renderStage(slug);

    expect(await screen.findByRole("button", { name: "Full screen", pressed: false }))
      .toBeInTheDocument();
  });

  it("redraws the same screen — the toolbar, grid and pager all survive the switch", async () => {
    renderStage();
    await userEvent.click(await screen.findByRole("button", { name: "Full screen" }));

    expect(screen.getByRole("button", { name: /^Create/ })).toBeInTheDocument();
    const grid = await screen.findByRole("table", { name: /In universe companies/i });
    await userEvent.click(within(grid).getByRole("button", { name: "Company column menu" }));
    // Portalled to the body rather than nested in the grid, so it cannot be clipped by the table's own
    // scroll box — see Popover's own doc comment.
    expect(screen.getByRole("textbox", { name: "Filter by company name" })).toBeInTheDocument();
    expect(within(grid).getByText("ACWA Power")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Full screen" })).toHaveAttribute("aria-pressed", "true");
  });

  it("collapses when the browser leaves full screen on its own", async () => {
    renderStage();
    const button = await screen.findByRole("button", { name: "Full screen" });
    await userEvent.click(button);

    await act(async () => fullscreenApi.setElement(null));

    // Escape, F11 and the browser's own control announce themselves only through fullscreenchange.
    expect(button).toHaveAttribute("aria-pressed", "false");
  });
});
