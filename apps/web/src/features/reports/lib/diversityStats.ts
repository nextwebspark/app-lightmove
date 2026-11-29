import type {
  GenderLevelRow,
  LocalNationalSplit,
  NationalityRow,
  ReportDiversity,
  SeniorityLevel,
} from "../api/types";
import { percent } from "./figures";

export const ALL_LEVELS_FILTER = "All levels";

/**
 * The localisation checker's requirements, in the order it offers them (`Position.dc.html`'s LOCAL_REQUIREMENT): how
 * the note says each, and which confirmed statuses meet it. The first is the default.
 */
export const LOCAL_REQUIREMENTS = [
  {
    label: "GCC nationals",
    phrase: "a GCC national",
    meets: (split: LocalNationalSplit) => split.uaeNationals + split.ksaNationals + split.otherGccNationals,
  },
  { label: "UAE nationals", phrase: "a UAE national", meets: (split: LocalNationalSplit) => split.uaeNationals },
  { label: "KSA nationals", phrase: "a KSA national", meets: (split: LocalNationalSplit) => split.ksaNationals },
  {
    label: "Other GCC nationals",
    phrase: "a GCC national from outside the UAE and KSA",
    meets: (split: LocalNationalSplit) => split.otherGccNationals,
  },
] as const;

export type LocalRequirement = (typeof LOCAL_REQUIREMENTS)[number];

export function requirementOf(label: string): LocalRequirement {
  return LOCAL_REQUIREMENTS.find((requirement) => requirement.label === label) ?? LOCAL_REQUIREMENTS[0];
}

/** Everyone whose status somebody confirmed, either way — the denominator every localisation figure uses. */
export function confirmedIn(split: LocalNationalSplit): number {
  return split.uaeNationals + split.ksaNationals + split.otherGccNationals + split.notLocalNationals;
}

export interface LocalisationStats {
  /** Executives with local-national status confirmed. */
  base: number;
  /** Not confirmed — counted on neither side. */
  unconfirmed: number;
  /** In groups too small to show even folded together — counted nowhere. */
  heldBack: number;
  uae: number;
  ksa: number;
  gcc: number;
  gccPct: number;
}

export function localisationStats(diversity: ReportDiversity): LocalisationStats {
  const split = diversity.localNationals;
  const base = confirmedIn(split);
  const gcc = LOCAL_REQUIREMENTS[0].meets(split);
  return {
    base,
    unconfirmed: split.notConfirmed,
    heldBack: diversity.localNationalHeldBack,
    uae: split.uaeNationals,
    ksa: split.ksaNationals,
    gcc,
    gccPct: percent(gcc, base),
  };
}

export interface NationalityStats {
  /** Everyone with a nationality recorded. */
  total: number;
  /** The largest country the server named; null while none is large enough to name. */
  largest: NationalityRow | null;
  largestPct: number;
  /** How many countries the folded row holds. */
  foldedCountries: number;
  /** Citizenships too few to show even folded together. */
  heldBack: number;
}

export function nationalityStats(diversity: ReportDiversity): NationalityStats {
  const total = diversity.nationalities.reduce((sum, row) => sum + row.total, 0);
  const largest = diversity.nationalities.find((row) => !row.folded) ?? null;
  return {
    total,
    largest,
    largestPct: largest ? percent(largest.total, total) : 0,
    foldedCountries: diversity.nationalities.find((row) => row.folded)?.countries ?? 0,
    heldBack: diversity.nationalityHeldBack,
  };
}

const SHORT_COUNTRY: Record<string, string> = { AE: "UAE", SA: "KSA", GB: "UK", US: "USA" };

/** The ring's centre is narrow: the four names the mockup shortens, shortened. */
export function shortNameOf(row: NationalityRow): string {
  return (row.countryCode && SHORT_COUNTRY[row.countryCode]) ?? row.nationality;
}

export interface FeasibilityFilter {
  requirement: string;
  level: string;
}

export interface Feasibility {
  qualifying: number;
  /** Everyone the filter's levels hold with local-national status confirmed, whatever it is. */
  scope: number;
  /** Those at the filter's levels nobody has confirmed — never counted, always said. */
  unconfirmedInScope: number;
  /** A level, or the folded row's label. */
  byLevel: { level: string; count: number; isInScope: boolean }[];
}

/**
 * How many mapped executives a client's local-national requirement can actually draw from, counted only where the team
 * confirmed the status.
 *
 * <p>Only the levels holding somebody confirmed are listed: a level of the unconfirmed alone says nothing yet. A level
 * that holds confirmed people but none meeting the requirement stays, because that zero <i>is</i> the answer.
 */
export function feasibility(diversity: ReportDiversity, filter: FeasibilityFilter): Feasibility {
  const requirement = requirementOf(filter.requirement);
  const isInScope = (level: string) => filter.level === ALL_LEVELS_FILTER || filter.level === level;
  const counted = diversity.localNationalByLevel.filter((row) => confirmedIn(row.split) > 0);
  const byLevel = counted.map((row) => ({
    level: row.level,
    count: requirement.meets(row.split),
    isInScope: isInScope(row.level),
  }));
  return {
    qualifying: byLevel.filter((row) => row.isInScope).reduce((sum, row) => sum + row.count, 0),
    scope: counted.filter((row) => isInScope(row.level)).reduce((sum, row) => sum + confirmedIn(row.split), 0),
    unconfirmedInScope: diversity.localNationalByLevel
      .filter((row) => isInScope(row.level))
      .reduce((sum, row) => sum + row.split.notConfirmed, 0),
    byLevel,
  };
}

/** Offering a level the checker cannot count would only ever answer zero. */
export function levelFilterOptions(diversity: ReportDiversity): string[] {
  return [
    ALL_LEVELS_FILTER,
    ...diversity.localNationalByLevel.filter((row) => confirmedIn(row.split) > 0).map((row) => row.level),
  ];
}

export interface GenderLevel {
  level: string;
  female: number;
  male: number;
  other: number;
  /** Everyone at this level with a gender on file — the denominator `femalePct` uses. */
  recorded: number;
  femalePct: number;
  /** The levels a folded row holds; empty for a level of its own. */
  foldedLevels: SeniorityLevel[];
}

export interface GenderStats {
  levels: GenderLevel[];
  female: number;
  male: number;
  other: number;
  /** Everyone with a gender on file in a group the server shows. Zero means the chapter has nothing to report. */
  recorded: number;
  /** Those of `recorded` with no seniority on file: in the overall share, on no bar of the pyramid. Zero if held back. */
  recordedWithoutLevel: number;
  unrecorded: number;
  /** Recorded in groups too small to show even folded together: in no share and on no bar. */
  heldBack: number;
  femalePct: number;
  /** Null until a level of its own has somebody recorded — a folded row is no level to call thinnest. */
  thinnest: GenderLevel | null;
  /** The tallest bar the pyramid must draw, so both wings scale to headcount rather than to share. */
  widest: number;
}

/**
 * The gender split of the pool, over the rows that carry one.
 *
 * <p>Every share here divides by `recorded`, never by the level's headcount: a level where two people
 * of nine have a gender on file is 50% female of the two, and calling that 11% would report the
 * silence as men. `unrecorded` is what the screen shows beside it so the reader can weigh the figure.
 */
export function genderStats(diversity: ReportDiversity): GenderStats {
  const levels = diversity.genderByLevel.map(toGenderLevel);
  const { female, male, other } = diversity.genderRecorded;
  const unplaced = diversity.genderWithoutLevel ?? { female: 0, male: 0, other: 0 };
  const recorded = female + male + other;
  const measured = levels.filter((level) => level.recorded > 0 && level.foldedLevels.length === 0);
  return {
    levels,
    female,
    male,
    other,
    recorded,
    recordedWithoutLevel: unplaced.female + unplaced.male + unplaced.other,
    unrecorded: diversity.genderUnrecorded,
    heldBack: diversity.genderHeldBack,
    femalePct: percent(female, recorded),
    thinnest: measured.reduce<GenderLevel | null>(
      (thinnest, level) => (thinnest === null || level.femalePct < thinnest.femalePct ? level : thinnest),
      null,
    ),
    widest: Math.max(...levels.flatMap((level) => [level.female, level.male]), 1),
  };
}

function toGenderLevel(row: GenderLevelRow): GenderLevel {
  const recorded = row.female + row.male + row.other;
  return {
    level: row.level,
    female: row.female,
    male: row.male,
    other: row.other,
    recorded,
    femalePct: percent(row.female, recorded),
    foldedLevels: row.foldedLevels,
  };
}
