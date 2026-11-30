import type { CandidateStatus } from "../features/candidates/api/types";
import type { Disclosure, LevelCount, Report, SeniorityLevel, TalentHub } from "../features/reports/api/types";

/**
 * A report as the server would answer it for a GCC food & beverage CFO search: 42 companies, 116
 * executives, in the shape `GET /projects/{id}/report` returns. The test fixture — the chapters agree
 * with each other, so a test can cross-check any two figures.
 */

const LEVELS: SeniorityLevel[] = ["Board", "C-Suite", "N-1", "N-2", "N-3"];

const WEEKLY = [8, 19, 24, 21, 20, 12, 8, 4];

/** Each week spread over its five working days, the Friday–Saturday weekend left empty; the last week is one day. */
function dailyFrom(weekly: number[], dayCount: number): number[] {
  const days: number[] = [];
  weekly.forEach((identified, week) => {
    const perDay = Math.floor(identified / 5);
    const remainder = identified - perDay * 5;
    for (let day = 0; day < 7 && days.length < dayCount; day += 1) {
      if (days.length === dayCount - 1 && week === weekly.length - 1) {
        days.push(identified);
      } else {
        days.push(day < 5 ? perDay + (day < remainder ? 1 : 0) : 0);
      }
    }
  });
  return days;
}

function levels(board: number, cSuite: number, n1: number, n2: number): LevelCount[] {
  return [
    { level: "Board", count: board },
    { level: "C-Suite", count: cSuite },
    { level: "N-1", count: n1 },
    { level: "N-2", count: n2 },
    { level: "N-3", count: 0 },
  ];
}

function hub(
  country: string,
  count: number,
  depth: LevelCount[],
  employers: string[],
  interested: number,
  gccNationals: number | null,
  localNationalConfirmed: number | null,
  female: number | null,
  recordedGender: number | null,
  medianPackage: number | null,
  point: [number, number] | null,
): TalentHub {
  return {
    country,
    count,
    depth,
    employers,
    interested,
    gccNationals,
    localNationalConfirmed,
    female,
    recordedGender,
    medianPackage,
    point: point === null ? null : { latitude: point[0], longitude: point[1] },
  };
}

function disclosure(
  id: string,
  fullName: string,
  company: string,
  title: string,
  country: string,
  status: CandidateStatus,
  totalPackage: number,
  fixed: number,
): Disclosure {
  return { id, fullName, company, title, country, status, fixed, totalPackage };
}

export const SAMPLE_REPORT: Report = {
  head: { universeCount: 42, executivesMapped: 116, truncated: false, generatedAt: "2026-09-08T07:40:00Z" },

  progress: {
    kickoff: "2026-07-21",
    targetDate: "2026-09-01",
    asOf: "2026-09-08",
    targetCompanies: 42,
    companiesCumulative: [0, 5, 11, 17, 23, 27, 29, 31],
    weekly: ["2026-07-27", "2026-08-03", "2026-08-10", "2026-08-17", "2026-08-24", "2026-08-31", "2026-09-07", "2026-09-14"].map(
      (weekEnding, week) => ({ weekEnding, identified: WEEKLY[week] }),
    ),
    daily: dailyFrom(WEEKLY, 50),
    daysSinceLastExecutive: 6,
  },

  market: {
    sectors: ["FMCG", "F&B", "Retail", "Agri", "Food Svc", "Other"],
    levels: LEVELS,
    cells: [
      ["FMCG", [3, 16, 13, 11]],
      ["F&B", [0, 12, 8, 6]],
      ["Retail", [0, 8, 6, 5]],
      ["Agri", [2, 7, 5, 0]],
      ["Food Svc", [0, 5, 4, 0]],
      ["Other", [0, 3, 2, 0]],
    ].flatMap(([sector, counts]) =>
      LEVELS.map((level, index) => ({
        sector: sector as string,
        level,
        count: (counts as number[])[index] ?? 0,
      })),
    ),
    withoutSector: 0,
    withoutSeniority: 0,
    slices: [
      {
        sector: "FMCG",
        level: "C-Suite",
        companies: ["Almarai", "Agthia Group", "IFFCO", "Pinehill Arabia"],
        executives: [
          { id: "e1", fullName: "Rami Khoury", company: "Almarai", status: "identified" },
          { id: "e2", fullName: "Sara Fadel", company: "Agthia Group", status: "engaged" },
          { id: "e3", fullName: "Hassan Noor", company: "IFFCO", status: "contacted" },
          { id: "e4", fullName: "Tariq Bahar", company: "Agthia Group", status: "interested" },
          { id: "e5", fullName: "Khalid Mansour", company: "Almarai", status: "offLimits" },
          { id: "e6", fullName: "Yara Kassem", company: "Pinehill Arabia", status: "interested" },
        ],
      },
      { sector: "FMCG", level: "N-1", companies: ["Almarai", "Agthia Group", "IFFCO"], executives: [] },
      { sector: "F&B", level: "C-Suite", companies: ["Savola Group", "Halwani Bros"], executives: [] },
    ],
    hubs: [
      hub("United Arab Emirates", 54, levels(2, 25, 18, 9), ["Unilever Gulf", "PepsiCo AMEA", "Agthia Group"], 19, 7, 52, 15, 53, 1_150_000, [23.4241, 53.8478]),
      hub("Saudi Arabia", 46, levels(2, 21, 16, 7), ["Almarai", "NADEC", "Savola Foods"], 18, 27, 44, 13, 45, 920_000, [23.8859, 45.0792]),
      // Two women of eight would single someone out, so the server holds Kuwait's female share back.
      hub("Kuwait", 8, levels(1, 4, 2, 1), ["Americana"], 3, 3, 8, null, null, 1_100_000, [29.3117, 47.4818]),
      // No point: the geocoder has not placed it yet, so the map draws three pins and the bars all four.
      hub("Egypt", 5, levels(0, 1, 2, 2), ["Juhayna"], 2, 0, 5, null, null, null, null),
    ],
    elsewhere: 3,
    unlocated: 0,
    companiesBySector: [
      { label: "FMCG", count: 14 },
      { label: "F&B", count: 9 },
      { label: "Retail", count: 7 },
      { label: "Agri", count: 6 },
      { label: "Food Svc", count: 4 },
      { label: "Other", count: 2 },
    ],
  },

  remuneration: {
    currency: "USD",
    fixedBand: { low: 560_000, high: 720_000 },
    packageBand: { low: 780_000, high: 1_100_000 },
    disclosures: [
      disclosure("d1", "H. Al-Zahrani", "Al Ain Farms", "VP Finance", "United Arab Emirates", "interested", 620_000, 450_000),
      disclosure("d2", "R. Al-Otaibi", "NADEC", "Finance Director", "Saudi Arabia", "interested", 700_000, 500_000),
      disclosure("d3", "M. Al-Dossari", "Savola Foods", "CFO", "Saudi Arabia", "interested", 780_000, 550_000),
      disclosure("d4", "A. Al-Harbi", "Agthia Group", "CFO", "United Arab Emirates", "engaged", 850_000, 580_000),
      disclosure("d5", "F. Al-Shammari", "IFFCO", "CFO", "United Arab Emirates", "engaged", 920_000, 625_000),
      disclosure("d6", "N. Al-Ghamdi", "Almarai", "Regional CFO", "Saudi Arabia", "engaged", 980_000, 685_000),
      disclosure("d7", "Y. Al-Subaie", "Americana", "CFO", "Kuwait", "engaged", 1_100_000, 715_000),
      disclosure("d8", "L. Al-Amri", "Panda Retail", "CFO", "Saudi Arabia", "notInterested", 1_130_000, 770_000),
      disclosure("d9", "T. Al-Rashidi", "Nestlé Middle East", "CFO", "United Arab Emirates", "notInterested", 1_160_000, 675_000),
      disclosure("d10", "D. Al-Anzi", "PepsiCo AMEA", "Regional CFO", "United Arab Emirates", "engaged", 1_190_000, 665_000),
      disclosure("d11", "K. Al-Muhanna", "Unilever Gulf", "CFO", "United Arab Emirates", "notInterested", 1_220_000, 670_000),
      disclosure("d12", "W. Al-Balawi", "Mondelez MENA", "CFO", "United Arab Emirates", "notInterested", 1_250_000, 700_000),
      disclosure("d13", "B. Al-Otaibi", "Coca-Cola MENA", "Regional CFO", "Qatar", "outOfScope", 1_300_000, 780_000),
      disclosure("d14", "Z. Al-Harthi", "LuLu Group", "Group CFO", "United Arab Emirates", "notInterested", 1_340_000, 938_000),
      disclosure("d15", "E. Al-Ghamdi", "Bel Group MENA", "Group CFO", "Saudi Arabia", "notInterested", 1_380_000, 800_000),
      disclosure("d16", "P. Al-Rasheed", "Kraft Heinz MENA", "Group CFO", "United Arab Emirates", "outOfScope", 1_450_000, 798_000),
    ],
    otherCurrency: 2,
    localNationalPay: { gccNationals: 10, notLocalNationals: 6, reliableFrom: 5, gccMedian: 950_000, notLocalMedian: 1_200_000 },
  },

  diversity: {
    levels: ["Board", "C-Suite", "N-1", "N-2"],
    smallestGroup: 3,
    otherGroupLabel: "Other / fewer than 3",
    // 116 executives: 110 with local-national status confirmed, 6 not — counted on neither side. Every cell is 0 or
    // 3+, as the server sends no smaller one.
    localNationals: { uaeNationals: 19, ksaNationals: 30, otherGccNationals: 9, notLocalNationals: 52, notConfirmed: 6 },
    localNationalByLevel: [
      { level: "Board", split: { uaeNationals: 0, ksaNationals: 0, otherGccNationals: 0, notLocalNationals: 5, notConfirmed: 0 }, foldedLevels: [] },
      { level: "C-Suite", split: { uaeNationals: 9, ksaNationals: 14, otherGccNationals: 4, notLocalNationals: 21, notConfirmed: 3 }, foldedLevels: [] },
      { level: "N-1", split: { uaeNationals: 6, ksaNationals: 9, otherGccNationals: 5, notLocalNationals: 15, notConfirmed: 3 }, foldedLevels: [] },
      { level: "N-2", split: { uaeNationals: 4, ksaNationals: 7, otherGccNationals: 0, notLocalNationals: 11, notConfirmed: 0 }, foldedLevels: [] },
    ],
    localNationalHeldBack: 0,
    nationalities: [
      { countryCode: "SA", nationality: "Saudi Arabia", total: 30, folded: false, countries: 1 },
      { countryCode: "AE", nationality: "United Arab Emirates", total: 19, folded: false, countries: 1 },
      { countryCode: "EG", nationality: "Egypt", total: 19, folded: false, countries: 1 },
      { countryCode: "GB", nationality: "United Kingdom", total: 16, folded: false, countries: 1 },
      { countryCode: "IN", nationality: "India", total: 14, folded: false, countries: 1 },
      { countryCode: "KW", nationality: "Kuwait", total: 9, folded: false, countries: 1 },
      { countryCode: null, nationality: "Other / fewer than 3", total: 5, folded: true, countries: 2 },
    ],
    nationalityUnrecorded: 4,
    nationalityHeldBack: 0,
    // Two executives nobody has recorded a gender for, so the "recorded" denominator is visibly not the headcount.
    // The Board's one woman would be named by its row, so the server holds its five back and counts them nowhere.
    genderByLevel: [
      { level: "C-Suite", female: 14, male: 36, other: 0, foldedLevels: [] },
      { level: "N-1", female: 13, male: 22, other: 3, foldedLevels: [] },
      { level: "N-2", female: 9, male: 12, other: 0, foldedLevels: [] },
    ],
    genderRecorded: { female: 36, male: 70, other: 3 },
    genderWithoutLevel: { female: 0, male: 0, other: 0 },
    genderUnrecorded: 2,
    genderHeldBack: 5,
  },
  aiAssisted: false,
};
