import type { SeniorityToken } from "../../../lib/seniority";
import type { CandidatePipelineStage, CandidateStatus } from "../../candidates/api/types";

/**
 * The talent mapping report as `GET /projects/{id}/report` answers it: a head and four chapters,
 * every figure aggregated live from the mandate's own rows. The screen derives its findings from
 * this in `lib/` and never invents a number the server did not state.
 */

export type SeniorityLevel = SeniorityToken;

export interface ReportHead {
  universeCount: number;
  executivesMapped: number;
  /** A row cap was hit: the chapters describe a sample, the totals above the whole. */
  truncated: boolean;
  generatedAt: string;
}

export interface WeeklyCount {
  /** ISO date the week ended on. */
  weekEnding: string;
  identified: number;
}

export interface ReportProgress {
  kickoff: string;
  targetDate: string | null;
  asOf: string;
  targetCompanies: number;
  /** Companies with at least one executive, cumulative, one entry per week from the kickoff week (index 0). */
  companiesCumulative: number[];
  weekly: WeeklyCount[];
  /** Executives identified per day from the kickoff day (index 0) to `asOf`. */
  daily: number[];
  daysSinceLastExecutive: number | null;
}

export interface MarketCell {
  sector: string;
  level: SeniorityLevel;
  count: number;
}

export interface SliceExecutive {
  id: string;
  fullName: string;
  company: string | null;
  status: CandidateStatus;
  statusLabel?: string;
  pipelineStage?: CandidatePipelineStage;
}

export interface MarketSlice {
  sector: string;
  level: SeniorityLevel;
  companies: string[];
  executives: SliceExecutive[];
}

export interface LevelCount {
  level: SeniorityLevel;
  count: number;
}

/** Where a hub sits — always a country centroid, marking the market rather than an address. */
export interface MapPoint {
  latitude: number;
  longitude: number;
}

/** One country the mapped talent sits in. Not a city: most rows carry a country and nothing finer. */
export interface TalentHub {
  country: string;
  count: number;
  depth: LevelCount[];
  employers: string[];
  interested: number;
  /**
   * Counts, not shares, and each against its own denominator — divide by what the server states. Each pair is null
   * where the server held the share back so no one is identifiable, and counts only levels the chapter shows alone.
   */
  gccNationals: number | null;
  /** The denominator for `gccNationals`: how many here have local-national status confirmed. */
  localNationalConfirmed: number | null;
  female: number | null;
  /** The denominator for `female`: how many of this hub's executives have a gender on file at all. */
  recordedGender: number | null;
  /** The middle disclosed package here, in the report's currency, or null where nobody disclosed one. */
  medianPackage: number | null;
  /** Null until the geocoder has placed the country. */
  point: MapPoint | null;
}

/** A hub the geocoder has placed — the only kind a map can draw. */
export type PlacedHub = TalentHub & { point: MapPoint };

export interface Breakdown {
  label: string;
  count: number;
}

export interface ReportMarket {
  sectors: string[];
  levels: SeniorityLevel[];
  cells: MarketCell[];
  withoutSector: number;
  withoutSeniority: number;
  slices: MarketSlice[];
  hubs: TalentHub[];
  elsewhere: number;
  unlocated: number;
  companiesBySector: Breakdown[];
}

export interface CompensationBand {
  low: number;
  high: number;
}

export interface Disclosure {
  id: string;
  fullName: string;
  company: string | null;
  title: string | null;
  country: string | null;
  status: CandidateStatus;
  statusLabel?: string;
  pipelineStage?: CandidatePipelineStage;
  /** Annual, whole units of the report's currency: base plus allowances. */
  fixed: number;
  /** Fixed plus bonus and long-term incentive. */
  totalPackage: number;
}

export interface ReportRemuneration {
  currency: string;
  fixedBand: CompensationBand | null;
  packageBand: CompensationBand | null;
  disclosures: Disclosure[];
  /** Packages on file in another currency — counted, never converted. */
  otherCurrency: number;
  /** Pay by local-national status, aggregated by the server: a disclosure names its executive, so carries none. */
  /** Staff only: null for a client seat, which reads every disclosure by name. */
  localNationalPay: LocalNationalPay | null;
}

/**
 * Disclosed total packages of GCC nationals against executives confirmed as no local national. Each median is null
 * until both sides hold `reliableFrom` disclosures.
 */
export interface LocalNationalPay {
  gccNationals: number;
  notLocalNationals: number;
  reliableFrom: number;
  gccMedian: number | null;
  notLocalMedian: number | null;
}

/** Executives by local-national status as the team confirmed it; `notConfirmed` is counted on neither side. */
export interface LocalNationalSplit {
  uaeNationals: number;
  ksaNationals: number;
  otherGccNationals: number;
  notLocalNationals: number;
  notConfirmed: number;
}

export interface LocalNationalLevel {
  /** A level, or the folded row's label. */
  level: string;
  split: LocalNationalSplit;
  /** The levels a folded row holds; empty for a level of its own. */
  foldedLevels: SeniorityLevel[];
}

/** One citizenship's headcount; the folded row (`countryCode` null) stands for `countries` countries too small to name. */
export interface NationalityRow {
  countryCode: string | null;
  nationality: string;
  total: number;
  folded: boolean;
  countries: number;
}

/**
 * One level's gender split, counted only from rows carrying one. The three add to the level's
 * *recorded* population, never to the level itself — everyone else is in `genderUnrecorded`. The folded row's
 * `level` is the chapter's `otherGroupLabel`, and `foldedLevels` names what it holds.
 */
export interface GenderLevelRow {
  level: string;
  female: number;
  male: number;
  other: number;
  foldedLevels: SeniorityLevel[];
}

/** A gender split counted only from rows carrying one. */
export interface GenderSplit {
  female: number;
  male: number;
  other: number;
}

/**
 * Chapter four, counted only from what the team recorded or confirmed (#1468) and only in aggregate: any group smaller
 * than `smallestGroup` is folded into `otherGroupLabel` by the server.
 */
export interface ReportDiversity {
  /** Every level somebody is mapped at. */
  levels: SeniorityLevel[];
  smallestGroup: number;
  otherGroupLabel: string;
  localNationals: LocalNationalSplit;
  localNationalByLevel: LocalNationalLevel[];
  /** Executives at levels too small to show even folded together: counted in no figure. */
  localNationalHeldBack: number;
  /** Citizenship by country, largest first, the folded row last. */
  nationalities: NationalityRow[];
  nationalityUnrecorded: number;
  /** Citizenships too few to show even folded together. */
  nationalityHeldBack: number;
  genderByLevel: GenderLevelRow[];
  /** Every recorded gender the chapter shows, with or without a level — the overall share's own counts. */
  genderRecorded: GenderSplit;
  /** Recorded genders of executives with no seniority on file, which no level's split can hold; null if held back. */
  genderWithoutLevel: GenderSplit | null;
  /** Executives with no gender on file. Never folded into `other`, which somebody did record. */
  genderUnrecorded: number;
  /** Recorded in groups too small to show even folded together: counted in no figure. */
  genderHeldBack: number;
}

export interface Report {
  head: ReportHead;
  progress: ReportProgress;
  market: ReportMarket;
  remuneration: ReportRemuneration;
  diversity: ReportDiversity;
  /**
   * A person decided on an AI draft on an assessment of the position (#1469): the footer says AI-assisted. The one
   * thing a client seat learns of any assessment.
   */
  aiAssisted: boolean;
}

/**
 * Researcher performance as `GET /projects/{id}/report/team` answers it — staff-only, attributed by
 * who filed each executive. The table and the pace are counted over `from`–`to`; coverage and the
 * company cards are the mandate as it stands.
 */
export type ResearcherRole = "LEAD" | "RESEARCHER" | "FORMER";

export interface SourcingQuality {
  contactPct: number;
  verifiedPct: number;
  compPct: number;
  level: "GOOD" | "ATTENTION";
}

/** One stage of a researcher's or a company's mix, in stage order. `status` holds the stage's key. */
export interface StatusCount {
  status: string;
  label?: string;
  colour?: string;
  count: number;
}

export interface SourcedExecutive {
  id: string;
  name: string;
  title: string | null;
  seniority: string | null;
  companyName: string | null;
  status: CandidateStatus;
  statusLabel?: string;
  pipelineStage?: CandidatePipelineStage;
  addedByName: string | null;
  addedAt: string;
}

export interface TeamKpis {
  executivesInRange: number;
  rangePerWeek: number;
  mandatePerWeek: number;
  coveredCompanies: number;
  targetCompanies: number;
  lastAddedAt: string | null;
  lastAddedBy: string | null;
}

export interface CoverageShare {
  userId: string;
  name: string;
  companies: number;
}

export interface Researcher {
  userId: string;
  name: string;
  avatarUrl: string | null;
  role: ResearcherRole;
  executives: number;
  companies: number;
  perDay: number;
  sharePct: number;
  lastAddedAt: string | null;
  /** Null for someone who filed nobody in the range. */
  quality: SourcingQuality | null;
  statusMix: StatusCount[];
  /** One count per day of the range. */
  daily: number[];
  recent: SourcedExecutive[];
}

export interface CompanyCoverage {
  triageCompanyId: string;
  name: string;
  industry: string | null;
  city: string | null;
  country: string | null;
  employees: number | null;
  stage: string;
  executives: number;
  contributors: number;
  lastAddedAt: string | null;
  statusMix: StatusCount[];
  quality: SourcingQuality;
  mappedExecutives: SourcedExecutive[];
}

export interface TeamPerformance {
  from: string;
  to: string;
  days: number;
  truncated: boolean;
  kpis: TeamKpis;
  coverage: CoverageShare[];
  researchers: Researcher[];
  companies: CompanyCoverage[];
  companiesTotal: number;
}

export type CompetencyPanel = "technical" | "behavioural";

/** One competency of the brief. `key` is opaque: what a score and a scenario's weight are keyed on. */
export interface RankingCriterion {
  key: string;
  panel: CompetencyPanel;
  name: string;
  description: string | null;
  /** The brief's own weight — the agreed baseline. */
  weight: number;
}

export interface RankedScore {
  key: string;
  /** 0–10, or null: unscored, which earns nothing. */
  score: number | null;
  hasEvidence: boolean;
}

export interface RankedAssessment {
  status: "draft" | "reviewed";
  updatedAt: string | null;
  reviewedAt: string | null;
  reviewedByName: string | null;
  /** Out of 100 at the brief's weighting, rounded as the drawer's Assessment tab rounds it, with no AI draft counted. */
  baselineOverall: number;
  scoredCount: number;
  criteriaCount: number;
  retiredCount: number;
  /** Competencies holding an AI draft nobody has confirmed: sent unscored, so they never shape the order (#1469). */
  unconfirmedCount: number;
  scores: RankedScore[];
}

export interface RankedCandidate {
  candidateId: string;
  personId: string;
  fullName: string;
  title: string | null;
  companyName: string | null;
  companyLogoUrl: string | null;
  enrichedAt: string | null;
  statusLabel: string | null;
  statusColour: string | null;
  stageLabel: string | null;
  outOfProcess: boolean;
  processingRestricted: boolean;
  assessment: RankedAssessment;
}

export interface RankingScenario {
  version: number;
  technicalShare: number;
  /** Every competency of today's brief. */
  weights: Record<string, number>;
  rationale: string | null;
  updatedAt: string;
  updatedByName: string | null;
  briefChangedSinceSaved: boolean;
  droppedCriteria: string[];
}

/** The Ranking chapter's read — staff-only. The order is computed on screen, since it moves with the scenario. */
export interface Ranking {
  criteria: RankingCriterion[];
  baselineTechnicalShare: number;
  candidates: RankedCandidate[];
  notAssessedCount: number;
  mappedCount: number;
  truncated: boolean;
  scenario: RankingScenario | null;
}

export interface SaveRankingScenario {
  version: number | null;
  technicalShare: number;
  weights: Record<string, number>;
  rationale: string | null;
}
