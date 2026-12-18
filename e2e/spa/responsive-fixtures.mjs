/**
 * Just enough of the API to render every screen, so the sweep needs no database.
 *
 * Payloads are deliberately awkward — long names, full teams, wide numbers. A fixture that fits
 * comfortably would let real overflow through.
 */

const WORKSPACE = {
  id: "ws-1",
  name: "Meridian Executive Partners",
  slug: "meridian",
  logoMark: "M",
  emailDomain: "meridian-partners.com",
  roles: ["ADMIN", "MEMBER"],
  joinedAt: "2026-03-01T00:00:00Z",
};

export const USER = {
  id: "user-1",
  email: "ada.lovelace@meridian-partners.com",
  fullName: "Ada Lovelace-Kensington",
  title: "Managing Partner",
  avatarUrl: null,
  emailVerified: true,
  hasPassword: true,
  platformActions: [],
  timezone: "Asia/Dubai",
  dateTime: {
    effective: { timeZone: "Asia/Dubai", dateFormat: "DD_MMM_YYYY", timeFormat: "H24" },
    own: { timeZone: null, dateFormat: null, timeFormat: null },
    deviceTimeZone: null,
    workspace: { timeZone: "Asia/Dubai", dateFormat: "DD_MMM_YYYY", timeFormat: "H24" },
  },
  language: { effective: "en", own: null, workspace: "en" },
  workspace: WORKSPACE,
  workspaces: [
    WORKSPACE,
    { ...WORKSPACE, id: "ws-2", name: "Northgate Leadership Advisory & Board Search", slug: "northgate", logoMark: "N", roles: ["MEMBER"] },
  ],
  pendingInvitations: [
    { id: "inv-1", workspaceId: "ws-harbourline", workspaceName: "Harbourline Executive Search Partners", role: "MEMBER", inviterName: "Omar Saleh" },
  ],
};

const team = (n) =>
  Array.from({ length: n }, (_, i) => ({
    memberId: `member-${i + 1}`,
    userId: i === 0 ? USER.id : `user-${i + 2}`,
    fullName: ["Ada Lovelace-Kensington", "Yara Haddad", "Tomas Brennan", "Wei Zhang"][i % 4],
    email: `person${i}@meridian-partners.com`,
    avatarUrl: null,
    projectRoles: [i === 0 ? "LEAD" : "RESEARCHER"],
  }));

export const PROJECTS = [
  {
    id: "proj-1",
    clientId: "client-1",
    clientName: "Emirates Global Aluminium",
    positionTitle: "Chief Operating Officer, Downstream Manufacturing",
    stage: "MAPPING",
    health: "OK",
    targetDate: "2026-11-30",
    team: team(4),
    representatives: [],
    companies: 128,
    candidates: 42,
    mappedCandidates: 42,
    engagedCandidates: 11,
    mappedCompanies: 81,
    createdAt: "2026-04-01T00:00:00Z",
  },
  {
    id: "proj-2",
    clientId: "client-2",
    clientName: "Qatar National Petrochemical",
    positionTitle: "Group Head of Digital Transformation",
    stage: "OUTREACH",
    health: "RISK",
    targetDate: "2026-09-15",
    team: team(2),
    representatives: [],
    companies: 64,
    candidates: 17,
    mappedCandidates: 17,
    engagedCandidates: 4,
    mappedCompanies: 22,
    createdAt: "2026-05-12T00:00:00Z",
  },
];

const ACTIVITY = {
  entries: [
    ["CANDIDATE_ADDED", {}, 2],
    ["CANDIDATE_ADDED", {}, 3],
    ["TRIAGE_BULK_ADDED", { added: "12", status: "DECLINED" }, 26],
    ["CANDIDATE_UPDATED", { status: "contacted" }, 30],
    ["POSITION_PUBLISHED", {}, 50],
    ["SPREADSHEET_IMPORTED", { fileName: "gcc-aluminium.xlsx", companiesCreated: "40", candidatesCreated: "18" }, 75],
    ["PROJECT_CREATED", {}, 90],
  ].map(([type, details, hoursAgo], i) => ({
    id: 100 - i,
    type,
    occurredAt: new Date(Date.now() - hoursAgo * 3_600_000).toISOString(),
    actorUserId: "user-3",
    actorName: "Yara Haddad",
    actorAvatarUrl: null,
    details,
  })),
  nextCursor: null,
};

const MEMBERS = team(4).map((seat, i) => ({
  memberId: seat.memberId,
  userId: seat.userId,
  fullName: seat.fullName,
  email: seat.email,
  avatarUrl: null,
  title: "Principal Consultant",
  roles: i === 0 ? ["ADMIN", "MEMBER"] : ["MEMBER"],
  status: "ACTIVE",
  joinedAt: "2026-03-01T00:00:00Z",
}));

const CLIENTS = [
  {
    id: "client-1",
    name: "Emirates Global Aluminium",
    type: "RETAINED",
    sector: "Metals & Mining",
    hqCountry: "United Arab Emirates",
    activeMandates: 3,
    deliveredMandates: 7,
    contacts: [{ id: "rep-1", fullName: "Noura Al Mansoori", avatarUrl: null, status: "ACTIVE" }],
    viewers: { total: 2, names: ["Noura Al Mansoori", "Khalid Rahman"] },
  },
  {
    id: "client-2",
    name: "Qatar National Petrochemical",
    type: "PROSPECT",
    sector: "Energy & Chemicals",
    hqCountry: "Qatar",
    activeMandates: 1,
    deliveredMandates: 2,
    contacts: [],
    viewers: { total: 0, names: [] },
  },
];

const COMPANY = (i) => ({
  apolloAccountId: `apollo-${i}`,
  companyName: `Gulf Industrial Holdings Company ${i}`,
  industry: "Industrial Manufacturing & Engineering Services",
  companyCountry: "United Arab Emirates",
  companyCity: "Abu Dhabi",
  numEmployees: 1000 + i * 37,
  annualRevenue: i % 3 === 0 ? 250000000 + i * 1000 : null,
  website: `https://gulf-industrial-${i}.com`,
  logoUrl: null,
  shortDescription: "Diversified industrial group operating across the Gulf Cooperation Council.",
  foundedYear: 1998,
  companyLinkedinUrl: null,
  facebookUrl: null,
  twitterUrl: null,
  companyPhone: "+971 2 555 0100",
  companyState: "Abu Dhabi",
  companyAddress: "Corniche Road, Al Bateen Tower, Floor 24",
  parentCompany: null,
  totalFunding: null,
  latestFunding: null,
  latestFundingAmount: null,
  lastRaisedAt: null,
  numberOfRetailLocations: null,
  keywords: ["manufacturing", "logistics", "petrochemicals", "engineering"],
  technologies: ["SAP", "Salesforce", "Oracle Cloud", "Microsoft Azure"],
  sicCodes: ["3341"],
  naicsCodes: ["331314"],
});

const COMPANIES = Array.from({ length: 12 }, (_, i) => COMPANY(i + 1));

const FACETS = {
  sectorGroups: [
    {
      name: "Industrials",
      industries: [
        { value: "manufacturing", label: "Manufacturing", count: 6100 },
        { value: "oil & energy", label: "Oil & Energy", count: 4300 },
      ],
    },
  ],
  adjacentIndustries: {},
  marketSegments: [{ value: "enterprise", label: "Enterprise", count: 3200 }],
  employeeBands: [
    { value: "1-10", label: "1-10", count: 12000 },
    { value: "1001-2000", label: "1001-2000", count: 900 },
  ],
  revenueBands: [{ value: "1M-10M", label: "1M-10M", count: 8000 }],
};

const EMPTY_FILTER = {
  industries: [],
  keywords: [],
  marketSegments: [],
  countries: [],
  employeeBands: [],
  revenueBands: [],
  employeeRange: null,
  revenueRange: null,
};

const STRATEGY = {
  filter: EMPTY_FILTER,
  offLimits: [],
  searches: [
    {
      id: "search-1",
      name: "GCC industrials, 1000+ staff",
      filter: EMPTY_FILTER,
      createdAt: "2026-06-01T00:00:00Z",
    },
  ],
};

const REPORT_LEVELS = ["Board", "C-Suite", "N-1", "N-2", "N-3"];
const levelCounts = (board, cSuite, n1, n2) =>
  REPORT_LEVELS.map((level, i) => ({ level, count: [board, cSuite, n1, n2, 0][i] }));

const REPORT = {
  head: { universeCount: 128, executivesMapped: 41, truncated: false, generatedAt: "2026-09-08T07:40:00Z" },
  progress: {
    kickoff: "2026-07-21",
    targetDate: "2026-09-30",
    asOf: "2026-09-08",
    targetCompanies: 128,
    companiesCumulative: [0, 4, 9, 15, 19, 24, 26, 27],
    weekly: ["2026-07-27", "2026-08-03", "2026-08-10", "2026-08-17", "2026-08-24", "2026-08-31", "2026-09-07", "2026-09-14"].map(
      (weekEnding, i) => ({ weekEnding, identified: [3, 7, 8, 6, 7, 5, 3, 2][i] }),
    ),
    daily: Array.from({ length: 50 }, (_, i) => (i % 7 < 5 ? 1 : 0)),
    daysSinceLastExecutive: 4,
  },
  market: {
    sectors: ["Oil & Energy", "Industrial Manufacturing", "Logistics"],
    levels: REPORT_LEVELS,
    cells: ["Oil & Energy", "Industrial Manufacturing", "Logistics"].flatMap((sector, s) =>
      REPORT_LEVELS.map((level, l) => ({ sector, level, count: [[1, 8, 6, 3, 0], [0, 6, 5, 2, 0], [0, 4, 3, 1, 0]][s][l] })),
    ),
    withoutSector: 2,
    withoutSeniority: 0,
    slices: [
      {
        sector: "Oil & Energy",
        level: "C-Suite",
        companies: ["ADNOC Distribution", "Masdar"],
        executives: [
          { id: "e1", fullName: "Yasmin El-Sayed", company: "ADNOC Distribution", status: "interested" },
          { id: "e2", fullName: "Omar Haddad", company: "Masdar", status: "engaged" },
        ],
      },
    ],
    hubs: [
      { country: "United Arab Emirates", count: 32, depth: levelCounts(1, 14, 11, 6), employers: ["ADNOC Distribution", "Masdar", "DP World"], interested: 10, gccNationals: 8, localNationalConfirmed: 30, female: 10, recordedGender: 31, medianPackage: 2200000, point: { latitude: 23.4241, longitude: 53.8478 } },
      { country: "Saudi Arabia", count: 7, depth: levelCounts(0, 4, 3, 0), employers: ["ACWA Power"], interested: 2, gccNationals: 4, localNationalConfirmed: 7, female: null, recordedGender: null, medianPackage: 1850000, point: { latitude: 23.8859, longitude: 45.0792 } },
    ],
    elsewhere: 2,
    unlocated: 0,
    companiesBySector: [
      { label: "Industrial Manufacturing & Engineering Services", count: 48 },
      { label: "Oil & Energy", count: 31 },
      { label: "Logistics & Supply Chain", count: 22 },
      { label: "Other", count: 27 },
    ],
  },
  remuneration: {
    currency: "AED",
    fixedBand: { low: 1200000, high: 1800000 },
    packageBand: { low: 1500000, high: 2300000 },
    disclosures: [
      { id: "e1", fullName: "Yasmin El-Sayed", company: "ADNOC Distribution", title: "CFO", country: "United Arab Emirates", status: "interested", fixed: 1650000, totalPackage: 2100000, note: null },
      { id: "e2", fullName: "Omar Haddad", company: "Masdar", title: "VP Finance", country: "United Arab Emirates", status: "engaged", fixed: 1400000, totalPackage: 1900000, note: "Within band." },
      { id: "e3", fullName: "Lina Said", company: "DP World", title: "Group CFO", country: "United Arab Emirates", status: "notInterested", fixed: 2200000, totalPackage: 3100000, note: "Above band." },
      { id: "e4", fullName: "Faisal Al-Amri", company: "ACWA Power", title: "CFO", country: "Saudi Arabia", status: "identified", fixed: 1500000, totalPackage: 2000000, note: null },
      { id: "e5", fullName: "Nour Khalil", company: "Masdar", title: "Finance Director", country: "United Arab Emirates", status: "contacted", fixed: 1100000, totalPackage: 1400000, note: null },
    ],
    otherCurrency: 1,
    localNationalPay: { gccNationals: 2, notLocalNationals: 3, reliableFrom: 5, gccMedian: null, notLocalMedian: null },
  },
  diversity: {
    levels: ["Board", "C-Suite", "N-1", "N-2"],
    smallestGroup: 3,
    otherGroupLabel: "Other / fewer than 3",
    localNationals: { uaeNationals: 12, ksaNationals: 7, otherGccNationals: 0, notLocalNationals: 18, notConfirmed: 3 },
    localNationalByLevel: [
      { level: "C-Suite", split: { uaeNationals: 5, ksaNationals: 4, otherGccNationals: 0, notLocalNationals: 7, notConfirmed: 3 }, foldedLevels: [] },
      { level: "N-1", split: { uaeNationals: 4, ksaNationals: 3, otherGccNationals: 0, notLocalNationals: 7, notConfirmed: 0 }, foldedLevels: [] },
      { level: "N-2", split: { uaeNationals: 3, ksaNationals: 0, otherGccNationals: 0, notLocalNationals: 4, notConfirmed: 0 }, foldedLevels: [] },
    ],
    localNationalHeldBack: 1,
    nationalities: [
      { countryCode: "AE", nationality: "United Arab Emirates", total: 12, folded: false, countries: 1 },
      { countryCode: "EG", nationality: "Egypt", total: 10, folded: false, countries: 1 },
      { countryCode: "SA", nationality: "Saudi Arabia", total: 7, folded: false, countries: 1 },
      { countryCode: "IN", nationality: "India", total: 6, folded: false, countries: 1 },
      { countryCode: null, nationality: "Other / fewer than 3", total: 4, folded: true, countries: 3 },
    ],
    nationalityUnrecorded: 2,
    nationalityHeldBack: 0,
    genderByLevel: [
      { level: "C-Suite", female: 5, male: 13, other: 0, foldedLevels: [] },
      { level: "N-1", female: 4, male: 10, other: 0, foldedLevels: [] },
      { level: "N-2", female: 3, male: 3, other: 0, foldedLevels: [] },
    ],
    genderRecorded: { female: 12, male: 26, other: 0 },
    genderWithoutLevel: { female: 0, male: 0, other: 0 },
    genderUnrecorded: 2,
    genderHeldBack: 1,
  },
};

const TRIAGE_COUNTS = { inUniverse: 128, shortlisted: 24, declined: 61 };

// Every third one is hand-typed, and a hand-typed company has no universe id to carry — which is
// also what decides whether its panel offers an Edit button.
const isManual = (i) => i % 3 === 0;

const TRIAGE_COMPANIES = Array.from({ length: 8 }, (_, i) => ({
  id: `triage-${i + 1}`,
  apolloAccountId: isManual(i) ? null : `apollo-${i + 1}`,
  status: "inUniverse",
  noteCount: 0,
  companyName: `Gulf Industrial Holdings Company ${i + 1}`,
  industry: "Industrial Manufacturing & Engineering Services",
  companyCountry: "United Arab Emirates",
  companyCity: "Abu Dhabi",
  numEmployees: 1000 + i * 37,
  annualRevenue: null,
  website: "https://gulf-industrial.example",
  companyLinkedinUrl: null,
  foundedYear: 1998,
  shortDescription: null,
  sourceUrl: null,
  logoUrl: null,
  source: isManual(i) ? "manual" : "strategy",
  addedAt: "2026-08-01T09:00:00.000Z",
}));

/**
 * Executives at the first three companies, so the grid's Executive/Title/Status columns are exercised
 * and the "same company, two rows" case is on screen. Company 1 carries two of them; companies 4-8
 * carry none, which is the "+ Add executive" slot.
 */
const CANDIDATES = [
  ["cand-1", "triage-1", "Yasmin El-Sayed", "VP Finance", "engaged"],
  ["cand-2", "triage-1", "Omar Haddad", "Chief Financial Officer", "interested"],
  ["cand-3", "triage-2", "Wei Ling Tan", "Group Chief Executive Officer", "contacted"],
  ["cand-4", "triage-3", "Stefan Lindqvist", "Managing Director", "identified"],
  // Nobody's employer in the universe: the row the In-universe stage appends after the companies.
  ["cand-5", null, "Nadia Rahman", "Group CFO", "identified"],
].map(([id, triageCompanyId, fullName, title, status]) => ({
  id,
  triageCompanyId,
  companyName: triageCompanyId ? "Gulf Industrial Holdings Company 1" : "An Unlisted Family Holding",
  fullName,
  title,
  seniority: "N-1",
  status,
  linkedinUrl: null,
  locationCountry: "United Arab Emirates",
  locationCity: "Dubai",
  yearsExperience: 18,
  summary: null,
  note: null,
  compensation: {
    currency: null, baseSalary: null, bonus: null, allowances: null,
    longTermIncentive: null, noticePeriod: null, allowanceLines: [], longTermIncentiveTypes: [],
    expectations: null,
  },
  career: [],
  languages: [],
  education: [],
  skills: [],
  source: "manual",
  sourceUrl: null,
  customFields: {},
  addedAt: "2026-08-02T09:00:00.000Z",
  enrichedAt: null,
  contacts: { emails: [], phones: [], emailsLookedUpAt: null, phonesLookedUpAt: null, source: null },
}));

const POSITION = {
  details: {
    roleTitle: "Chief Operating Officer, Downstream Manufacturing",
    department: "Group Operations",
    locationCity: "Abu Dhabi",
    locationCountry: "United Arab Emirates",
    employmentType: "FULL_TIME_PERMANENT",
    seniority: "N_MINUS_1",
    responsibilities: [
      { text: "Multi-site operational delivery", source: "DOCUMENT" },
      { text: "Performance and productivity", source: "TEMPLATE" },
      { text: "Operating-model design", source: "MANUAL" },
    ],
    narrative: "The group is consolidating four downstream plants under one operating leader.",
    // A brief a document has been read into, so the sweep sees the provenance glyphs too.
    fieldSources: {
      department: "TEMPLATE",
      locationCity: "DOCUMENT",
      locationCountry: "DOCUMENT",
      employmentType: "TEMPLATE",
      seniority: "MANUAL",
      narrative: "TEMPLATE",
    },
  },
  context: {
    mandateReason: "GROWTH_EXPANSION",
    businessDriver: "Consolidate four plants under one operating leader before the next capital phase.",
    strategicPriorities: [
      { name: "Operational excellence", selected: true },
      { name: "Capital discipline", selected: true },
      { name: "Talent development", selected: false },
    ],
    confidential: true,
    internalContext: "Succession for a retiring incumbent, confidential until Q4.",
    fieldSources: { mandateReason: "DOCUMENT", businessDriver: "DOCUMENT" },
  },
  reporting: {
    orgChart: [
      {
        nodeId: "11111111-1111-4111-8111-111111111111",
        parentNodeId: null,
        title: "Group Chief Executive Officer",
        name: "Hassan Al Marri",
        mandateSeat: false,
        canvasX: null,
        canvasY: null,
      },
      {
        nodeId: "22222222-2222-4222-8222-222222222222",
        parentNodeId: "11111111-1111-4111-8111-111111111111",
        title: null,
        name: null,
        mandateSeat: true,
        canvasX: null,
        canvasY: null,
      },
      {
        nodeId: "33333333-3333-4333-8333-333333333333",
        parentNodeId: "22222222-2222-4222-8222-222222222222",
        title: "Plant Director, Ruwais",
        name: "Layla Nasser",
        mandateSeat: false,
        canvasX: null,
        canvasY: null,
      },
      {
        nodeId: "44444444-4444-4444-8444-444444444444",
        parentNodeId: "22222222-2222-4222-8222-222222222222",
        title: "Head of Supply Chain",
        name: null,
        mandateSeat: false,
        canvasX: null,
        canvasY: null,
      },
    ],
    teamSize: "1,400 across the four plants",
    targetStart: "2026-11-30",
    noticeValue: 3,
    noticeUnit: "MONTHS",
    fieldSources: { teamSize: "DOCUMENT", noticeValue: "DOCUMENT", noticeUnit: "DOCUMENT" },
  },
  compensation: {
    currency: "AED",
    salaryMin: 1200000,
    salaryMax: 1800000,
    baseSalaryMode: "ANNUAL",
    bonusValue: 35,
    bonusBasis: "PERCENT_OF_BASE",
    incentiveType: "LTIP_CASH",
    incentiveAmount: 900000,
    incentiveVesting: "Three-year performance share plan",
    benefits: [
      { name: "Housing allowance", amount: 30000, frequency: "MONTHLY" },
      { name: "Schooling", amount: 90000, frequency: "YEARLY" },
      { name: "Annual flights home", amount: null, frequency: "YEARLY" },
    ],
  },
  assessment: {
    criteria: [
      {
        text: "Ran a multi-site downstream manufacturing P&L above USD 500m",
        mode: "REQUIRED",
        source: "TEMPLATE",
      },
      { text: "GCC operating experience", mode: "PREFERRED", source: "DOCUMENT" },
    ],
    technical: [
      {
        name: "Operational excellence",
        description: "Runs the operation on measures",
        weight: 40,
        source: "DOCUMENT",
      },
      { name: "Capital projects", description: null, weight: 35, source: "TEMPLATE" },
      { name: "Commercial acumen", description: null, weight: 25, source: "MANUAL" },
    ],
    behavioural: [
      { name: "Executive presence", description: null, weight: 50, source: "TEMPLATE" },
      { name: "Change leadership", description: null, weight: 50, source: "DOCUMENT" },
    ],
    technicalShare: 60,
  },
  publication: { publishedAt: null, publishedBy: null },
  document: null,
};

/** Path suffix -> payload, matched against the pathname. */
const WORKSPACE_DETAIL = {
  id: WORKSPACE.id,
  name: WORKSPACE.name,
  slug: WORKSPACE.slug,
  logoMark: WORKSPACE.logoMark,
  emailDomain: "meridian-partners.com",
  calendarSync: "RECALL",
  defaultRegion: "Middle East",
  defaultCurrency: "AED",
  plan: "PROFESSIONAL",
  memberCount: 4,
  createdAt: "2026-03-01T00:00:00Z",
  // Settings → General reads the persona (V69) and fell over on a fixture written before it existed.
  persona: {
    summary: "Executive search across the GCC's financial services and energy sectors.",
    sectors: ["Financial Services", "Energy"],
    competitors: [],
    geographies: ["United Arab Emirates", "Saudi Arabia"],
    notes: null,
  },
  dateTime: {
    timeZone: null,
    dateFormat: null,
    timeFormat: null,
    suggestedTimeZone: "Asia/Dubai",
    suggestedFrom: "United Arab Emirates",
    membersAutomatic: 3,
  },
};

/** Researcher performance, the report's staff-only read — two researchers over the last 30 days. */
const TEAM_PERFORMANCE = {
  from: "2026-08-10",
  to: "2026-09-08",
  days: 30,
  truncated: false,
  kpis: {
    executivesInRange: 40, rangePerWeek: 9.3, mandatePerWeek: 11.6, coveredCompanies: 31,
    targetCompanies: 42, lastAddedAt: "2026-09-06T09:00:00Z", lastAddedBy: "Yara Haddad",
  },
  coverage: [
    { userId: "u-yara", name: "Yara Haddad", companies: 19 },
    { userId: "u-omar", name: "Omar Khoury", companies: 12 },
  ],
  researchers: [
    {
      userId: "u-yara", name: "Yara Haddad", avatarUrl: null, role: "LEAD", executives: 28, companies: 9,
      perDay: 0.9, sharePct: 70, lastAddedAt: "2026-09-06T09:00:00Z",
      quality: { contactPct: 64, verifiedPct: 40, compPct: 52, level: "GOOD" },
      statusMix: [{ status: "identified", count: 18 }, { status: "engaged", count: 10 }],
      daily: Array.from({ length: 30 }, (_, day) => (day % 3 === 0 ? 2 : 0)),
      recent: [],
    },
    {
      userId: "u-omar", name: "Omar Khoury", avatarUrl: null, role: "RESEARCHER", executives: 12, companies: 5,
      perDay: 0.4, sharePct: 30, lastAddedAt: "2026-09-01T09:00:00Z",
      quality: { contactPct: 20, verifiedPct: 0, compPct: 10, level: "ATTENTION" },
      statusMix: [{ status: "identified", count: 12 }],
      daily: Array.from({ length: 30 }, (_, day) => (day % 5 === 0 ? 1 : 0)),
      recent: [],
    },
  ],
  companies: [],
  companiesTotal: 31,
};

/** Settings → Integrations, one card of each kind: shared, shared with the admin-consent link, and an own app saved. */
const INTEGRATIONS = {
  ownAppsOffered: true,
  recallOffered: true,
  providers: [
    {
      provider: "GOOGLE",
      mode: "SHARED",
      clientId: null,
      tenantId: null,
      secretExpiresOn: null,
      secretSet: false,
      sharedOffered: true,
      redirectUri: "https://beta.uncava.com/api/v1/outreach/mailbox/callback",
      scopes: ["openid", "email", "https://www.googleapis.com/auth/gmail.send"],
      adminConsentUrl: null,
      ownAppGuideUrl: null,
      sharedAppGuideUrl: null,
      updatedAt: null,
      adminConsentedAt: null,
      adminConsentTenantId: null,
      connectionsThroughApp: 4,
      secretHint: null,
      secretSavedAt: null,
      secretSavedBy: null,
      keysCheckedAt: null,
      keysRefusedWith: null,
    },
    {
      provider: "MICROSOFT",
      mode: "SHARED",
      clientId: null,
      tenantId: null,
      secretExpiresOn: null,
      secretSet: false,
      sharedOffered: true,
      redirectUri: "https://beta.uncava.com/api/v1/outreach/mailbox/callback",
      scopes: ["offline_access", "User.Read", "Mail.Send", "Mail.ReadBasic", "Calendars.ReadWrite"],
      // Long and unbroken on purpose: it must wrap at phone width rather than push the page sideways.
      adminConsentUrl:
        "https://login.microsoftonline.com/organizations/adminconsent?client_id=6f1c2a7e-0b3d-4c8e-9a51-2d7f3e8b9c10&redirect_uri=https%3A%2F%2Fbeta.uncava.com%2Fsettings%2Fintegrations",
      ownAppGuideUrl: null,
      sharedAppGuideUrl: null,
      updatedAt: null,
      adminConsentedAt: null,
      adminConsentTenantId: null,
      connectionsThroughApp: 6,
      secretHint: null,
      secretSavedAt: null,
      secretSavedBy: null,
      keysCheckedAt: null,
      keysRefusedWith: null,
    },
    {
      provider: "ZOOM",
      mode: "OWN",
      clientId: "Xr2k9QpLT4mVq8ZbN3wE",
      tenantId: null,
      secretExpiresOn: null,
      secretSet: true,
      sharedOffered: false,
      redirectUri: "https://beta.uncava.com/api/v1/outreach/zoom/callback",
      scopes: ["meeting:write:meeting", "meeting:update:meeting", "meeting:delete:meeting", "user:read:user"],
      adminConsentUrl: null,
      ownAppGuideUrl: "https://uncava.com/help/zoom-own-app",
      sharedAppGuideUrl: null,
      updatedAt: "2026-10-02T10:00:00Z",
      adminConsentedAt: null,
      adminConsentTenantId: null,
      connectionsThroughApp: 2,
      secretHint: "T9wd",
      secretSavedAt: "2026-10-02T10:00:00Z",
      secretSavedBy: "Yara Haddad",
      keysCheckedAt: "2026-10-02T10:00:00Z",
      keysRefusedWith: null,
    },
  ],
};

// An invoiced Core workspace with credits to spare: the topbar chip stays away, as it does below 80%.
const BILLING = {
  plan: { code: "CORE", name: "Core" },
  interval: "MONTHLY",
  seats: 4,
  seatPriceFils: 29900,
  status: "INVOICED",
  renewsAt: "2099-01-01T00:00:00Z",
  credits: { monthly: 200, left: 180, bought: 0, given: 0, usedPercent: 10, level: "OK", resetsAt: "2099-01-01T00:00:00Z" },
  prices: { email: 1, phone: 5 },
  paymentMethod: { kind: "INVOICED" },
  stripeOffered: false,
  plans: [],
  packs: [],
  trialEndsAt: null,
  contactEmail: "billing@uncava.com",
};

const ROUTES = [
  ["/workspace/integrations", INTEGRATIONS],
  ["/companies/facets", FACETS],
  [
    "/countries",
    {
      countries: [
        { code: "AE", name: "United Arab Emirates", spellings: ["uae"] },
        { code: "SA", name: "Saudi Arabia", spellings: ["ksa"] },
      ],
      markets: ["United Arab Emirates", "Saudi Arabia"],
    },
  ],
  ["/companies/search", { companies: [] }],
  ["/auth/refresh", { accessToken: "stub-access-token", expiresIn: 900 }],
  ["/auth/me", USER],
  ["/auth/providers", { providers: [] }],
  ["/auth/sessions", []],
  ["/billing", BILLING],
  ["/invitations/pending-count", { count: 0 }],
  ["/workspace", WORKSPACE_DETAIL],
  ["/members", MEMBERS],
  ["/invitations", []],
  ["/clients", CLIENTS],
  ["/projects", PROJECTS],
];

// The Outreach page: a queue of two, one conversation open, and a connected mailbox.
const OUTREACH_TASK = {
  taskId: "task-1",
  title: "Reply to Fatima with call times",
  kind: "email",
  rule: "reply",
  dueAt: "2026-10-22T13:00:00Z",
  assignee: { userId: "user-1", fullName: "Yara Haddad", avatarUrl: null },
};
const OUTREACH_EXECUTIVE = {
  candidateId: "cand-1",
  personId: "person-1",
  fullName: "Fatima Al Mazrouei",
  title: "Chief Financial Officer",
  companyName: "Emirates Global Aluminium",
  triageCompanyId: null,
  status: "interested",
  statusLabel: "Interested",
  statusColour: "green",
  pipelineStage: { key: "interested", label: "Interested", colour: "green", kind: "active", position: 3 },
  addedAt: "2026-09-20T05:00:00Z",
  statusChangedAt: "2026-10-01T05:00:00Z",
  nextAction: null,
  clientVisible: false,
};
const CONVERSATION_LIST = {
  counts: { needs: 2, scheduled: 1 },
  nextScheduledAt: "2026-10-22T05:00:00Z",
  rows: [
    {
      ...OUTREACH_EXECUTIVE,
      enrichedAt: null,
      group: "NEEDS_REPLY",
      action: OUTREACH_TASK,
      run: null,
      latest: { channel: "EMAIL", direction: "INBOUND", kind: "REPLY", at: "2026-10-21T09:18:00Z", preview: "I would be open to a confidential discussion about the role and its remit." },
      lastSentAt: "2026-10-20T05:00:00Z",
      scheduledAt: null,
      lastActivityAt: "2026-10-21T09:18:00Z",
    },
    {
      ...OUTREACH_EXECUTIVE,
      candidateId: "cand-2",
      personId: "person-2",
      fullName: "Noura Al Thani",
      enrichedAt: null,
      group: "ATTENTION",
      action: null,
      run: null,
      latest: { channel: "EMAIL", direction: "INBOUND", kind: "BOUNCE", at: "2026-10-20T05:00:00Z", preview: null },
      lastSentAt: "2026-10-19T05:00:00Z",
      scheduledAt: null,
      lastActivityAt: "2026-10-20T05:00:00Z",
    },
  ],
  truncated: false,
};
const OUTREACH_MESSAGE = {
  channel: "EMAIL",
  format: "TEXT",
  fromAddress: "yara.haddad@firm.example",
  toAddress: "fatima@ega.example",
  senderUserId: "user-1",
  senderName: "Yara Haddad",
  enrollmentId: null,
  failReason: null,
  attachments: [],
};
const CONVERSATION = {
  executive: OUTREACH_EXECUTIVE,
  openTasks: [OUTREACH_TASK],
  currentRun: { run: null, steps: [] },
  keyDates: { addedAt: "2026-09-20T05:00:00Z", firstContactedAt: "2026-10-20T05:00:00Z", repliedAt: "2026-10-21T09:18:00Z", lastActivityAt: "2026-10-21T09:18:00Z" },
  contact: {
    emails: [{ address: "fatima.almazrouei@ega.example", kind: "work", verified: true, status: null, source: "contactout", foundAt: null }],
    phones: [],
    locationCity: "Dubai",
    locationCountry: "United Arab Emirates",
    doNotContact: false,
  },
  composer: { replySubject: "Re: CFO search — a confidential introduction", replyStopsRun: false, emailSentMovesTo: null, attachmentLimits: { maxFiles: 5, maxFileBytes: 3000000, maxTotalBytes: 10485760 } },
  events: [
    {
      type: "MESSAGE",
      at: "2026-10-21T09:18:00Z",
      message: { ...OUTREACH_MESSAGE, id: "msg-2", direction: "INBOUND", kind: "REPLY", status: "RECEIVED", at: "2026-10-21T09:18:00Z", subject: null, text: "I would be open to a confidential discussion. Thursday afternoon could work well for me, ideally after three.", sequenceName: null, stepNumber: null, stepCount: null },
    },
    {
      type: "MESSAGE",
      at: "2026-10-20T05:00:00Z",
      message: { ...OUTREACH_MESSAGE, id: "msg-1", direction: "OUTBOUND", kind: "SEQUENCE_STEP", status: "SENT", at: "2026-10-20T05:00:00Z", subject: "CFO search — a confidential introduction", text: "Fatima, I lead a confidential search for a Group CFO and your name came up more than once.", sequenceName: "CFO — first approach", stepNumber: 1, stepCount: 3 },
    },
  ],
  truncated: false,
};
const MAILBOX = {
  offered: true,
  providers: ["google", "microsoft"],
  bookingLinkOffered: false,
  connection: {
    address: "yara.haddad@firm.example",
    provider: "google",
    status: "ACTIVE",
    dailyCap: 50,
    timeZone: "Asia/Dubai",
    connectedAt: "2026-10-01T09:00:00Z",
    bookingLink: null,
    movesOffNylas: false,
    runsStoppedByMove: 0,
    liveSequences: 1,
    livePeople: 4,
    readsReplies: true,
    reconnectToReadReplies: false,
    sentToday: 12,
    scheduledEmails: 1,
  },
};
const OUTREACH_PEOPLE = {
  counts: { enrolled: 0, emailsSent: 0, reached: 0, replied: 0, inFlight: 0, bounced: 0, stopped: 0, booked: 0 },
  nextSendAt: null,
  people: [],
};

/**
 * @param pathname the request path
 * @param search   the query string, because two reads of the candidates endpoint differ only by it —
 *                 the people at this page's companies, and the ones mapped to no company at all.
 */
export function payloadFor(pathname, search = "") {
  if (pathname.endsWith("/auth/csrf")) return {};

  if (/\/projects\/[^/]+\/activity/.test(pathname)) return ACTIVITY;

  if (/\/projects\/[^/]+\/outreach\/conversations\/[^/]+$/.test(pathname)) return CONVERSATION;
  if (/\/projects\/[^/]+\/outreach\/conversations$/.test(pathname)) return CONVERSATION_LIST;
  if (/\/projects\/[^/]+\/outreach\/people$/.test(pathname)) return OUTREACH_PEOPLE;
  if (pathname.endsWith("/outreach/mailbox")) return MAILBOX;
  // In universe's Pipeline view and Home's Needs your attention read these.
  if (/\/projects\/[^/]+\/pipeline$/.test(pathname)) return { rows: [], stageCounts: [], total: 0 };
  if (pathname.endsWith("/workspace/pipeline")) return { stages: [] };
  if (pathname.endsWith("/me/outreach/needs")) return { rows: [], total: 0, truncated: false };
  if (pathname.endsWith("/me/meetings/today")) return { meetings: [] };
  if (pathname.endsWith("/me/tasks")) {
    return { tasks: [], counts: { today: 0, overdue: 0, upcoming: 0, assignedByMe: 0 }, hasMore: false };
  }
  // Before the candidates read below: an executive's tasks sit beneath their candidate path.
  if (/\/projects\/[^/]+\/candidates\/[^/]+\/tasks/.test(pathname)) return { open: [], done: [], doneCount: 0 };
  // The composer's Attach reads the person's documents beneath the same path.
  if (/\/projects\/[^/]+\/candidates\/[^/]+\/documents$/.test(pathname)) return [];

  if (/\/projects\/[^/]+\/strategy\/companies/.test(pathname))
    return { companies: COMPANIES, totalCount: 71822, page: 0, size: 25 };
  if (/\/projects\/[^/]+\/strategy/.test(pathname)) return STRATEGY;
  if (/\/projects\/[^/]+\/candidates/.test(pathname)) {
    const unmapped = new URLSearchParams(search).get("unmapped") === "true";
    const answer = CANDIDATES.filter((c) => (c.triageCompanyId === null) === unmapped);
    return { candidates: answer, totalCount: answer.length, page: 0, size: 25 };
  }
  if (/\/projects\/[^/]+\/triage/.test(pathname))
    return {
      companies: TRIAGE_COMPANIES,
      totalCount: TRIAGE_COUNTS.inUniverse,
      page: 0,
      size: 25,
      counts: TRIAGE_COUNTS,
    };
  // Before the report itself: /report would match this path too and hand the team panel the wrong shape.
  if (/\/projects\/[^/]+\/report\/team/.test(pathname)) return TEAM_PERFORMANCE;
  if (/\/projects\/[^/]+\/report/.test(pathname)) return REPORT;
  // The Companies grid asks only for the brief's package, to offer its currency to a new executive.
  if (/\/projects\/[^/]+\/position\/compensation$/.test(pathname)) return POSITION.compensation;
  if (/\/projects\/[^/]+\/position/.test(pathname)) return POSITION;
  if (/\/projects\/[^/]+$/.test(pathname)) {
    const id = pathname.split("/").pop();
    return PROJECTS.find((p) => p.id === id) ?? PROJECTS[0];
  }

  const match = ROUTES.find(([suffix]) => pathname.endsWith(suffix));
  return match ? match[1] : [];
}
