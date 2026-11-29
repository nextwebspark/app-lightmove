import { describe, expect, it } from "vitest";
import { SAMPLE_REPORT } from "../../../test/sampleReport";
import {
  ALL_LEVELS_FILTER,
  feasibility,
  genderStats,
  levelFilterOptions,
  LOCAL_REQUIREMENTS,
  localisationStats,
  nationalityStats,
  shortNameOf,
} from "./diversityStats";

/** Localisation counts only confirmed status; the unconfirmed are said, never counted on either side. */
describe("localisationStats", () => {
  it("divides by the executives with local-national status confirmed", () => {
    const stats = localisationStats(SAMPLE_REPORT.diversity);

    expect(stats.base).toBe(110);
    expect(stats.unconfirmed).toBe(6);
    expect(stats.uae).toBe(19);
    expect(stats.ksa).toBe(30);
    expect(stats.gcc).toBe(58);
    expect(stats.gccPct).toBe(53);
    expect(stats.heldBack).toBe(0);
  });

  it("carries the executives the server held back, counted in no figure", () => {
    const stats = localisationStats({ ...SAMPLE_REPORT.diversity, localNationalHeldBack: 2 });

    expect(stats.heldBack).toBe(2);
    expect(stats.base).toBe(110);
  });
});

describe("nationalityStats", () => {
  it("names the largest country and how many the folded row holds", () => {
    const stats = nationalityStats(SAMPLE_REPORT.diversity);

    expect(stats.total).toBe(112);
    expect(stats.largest?.nationality).toBe("Saudi Arabia");
    expect(stats.largestPct).toBe(27);
    expect(stats.foldedCountries).toBe(2);
    expect(shortNameOf(stats.largest!)).toBe("KSA");
  });

  it("names no largest country when every one is folded", () => {
    const stats = nationalityStats({
      ...SAMPLE_REPORT.diversity,
      nationalities: [{ countryCode: null, nationality: "Other / fewer than 3", total: 2, folded: true, countries: 2 }],
    });

    expect(stats.largest).toBeNull();
    expect(stats.total).toBe(2);
  });

  it("carries the citizenships held back because even folded they are fewer than three", () => {
    expect(nationalityStats({ ...SAMPLE_REPORT.diversity, nationalityHeldBack: 1 }).heldBack).toBe(1);
  });
});

describe("feasibility", () => {
  const diversity = SAMPLE_REPORT.diversity;

  it("counts GCC nationals across every level by default, and says how many are not confirmed", () => {
    const fit = feasibility(diversity, { requirement: LOCAL_REQUIREMENTS[0].label, level: ALL_LEVELS_FILTER });

    expect(fit.qualifying).toBe(58);
    expect(fit.scope).toBe(110);
    expect(fit.unconfirmedInScope).toBe(6);
  });

  it("narrows to one status at one level", () => {
    const fit = feasibility(diversity, { requirement: "KSA nationals", level: "C-Suite" });

    expect(fit.qualifying).toBe(14);
    expect(fit.scope).toBe(48);
    expect(fit.unconfirmedInScope).toBe(3);
    expect(fit.byLevel.find((l) => l.level === "C-Suite")?.isInScope).toBe(true);
    expect(fit.byLevel.find((l) => l.level === "Board")?.isInScope).toBe(false);
  });

  it("says none when a requirement has nobody at a level that holds confirmed people", () => {
    const fit = feasibility(diversity, { requirement: "Other GCC nationals", level: "Board" });

    expect(fit.qualifying).toBe(0);
    expect(fit.scope).toBe(5);
    expect(fit.byLevel.find((l) => l.level === "Board")?.count).toBe(0);
  });

  it("counts the folded row as a scope of its own, by its label", () => {
    const folded = {
      ...diversity,
      localNationalByLevel: [
        ...diversity.localNationalByLevel.filter((row) => row.level !== "Board"),
        {
          level: "Other / fewer than 3",
          split: { uaeNationals: 0, ksaNationals: 3, otherGccNationals: 0, notLocalNationals: 3, notConfirmed: 0 },
          foldedLevels: ["Board" as const, "N-3" as const],
        },
      ],
    };
    const fit = feasibility(folded, { requirement: "KSA nationals", level: "Other / fewer than 3" });

    expect(fit.qualifying).toBe(3);
    expect(fit.scope).toBe(6);
    expect(levelFilterOptions(folded)).toContain("Other / fewer than 3");
  });

  it("leaves out a level where nobody is confirmed", () => {
    const unconfirmed = {
      ...diversity,
      localNationalByLevel: diversity.localNationalByLevel.map((row) =>
        row.level === "Board"
          ? { ...row, split: { uaeNationals: 0, ksaNationals: 0, otherGccNationals: 0, notLocalNationals: 0, notConfirmed: 5 } }
          : row,
      ),
    };
    const fit = feasibility(unconfirmed, { requirement: "GCC nationals", level: ALL_LEVELS_FILTER });

    expect(fit.byLevel.map((l) => l.level)).toEqual(["C-Suite", "N-1", "N-2"]);
    expect(fit.unconfirmedInScope).toBe(11);
    expect(levelFilterOptions(unconfirmed)).toEqual([ALL_LEVELS_FILTER, "C-Suite", "N-1", "N-2"]);
  });
});

/** Gender, counted only where it was recorded — the shares must never divide by the headcount. */
describe("genderStats", () => {
  const stats = genderStats(SAMPLE_REPORT.diversity);

  it("divides every share by the executives actually recorded, not by the headcount", () => {
    // 114 of the 116 mapped executives have a gender on file; the Board's five are held back, so the share is of
    // the 109 shown, 36 of them women.
    expect(stats.recorded).toBe(109);
    expect(stats.heldBack).toBe(5);
    expect(stats.unrecorded).toBe(2);
    expect(stats.female).toBe(36);
    expect(stats.femalePct).toBe(33);

    const cSuite = stats.levels.find((level) => level.level === "C-Suite");
    expect(cSuite).toMatchObject({ female: 14, male: 36, recorded: 50, femalePct: 28 });
  });

  it("names the thinnest level by share", () => {
    expect(stats.thinnest?.level).toBe("C-Suite");
    expect(stats.thinnest?.femalePct).toBe(28);
  });

  it("never calls the folded row the thinnest level", () => {
    const folded = genderStats({
      ...SAMPLE_REPORT.diversity,
      genderByLevel: [
        { level: "C-Suite", female: 14, male: 36, other: 0, foldedLevels: [] },
        { level: "Other / fewer than 3", female: 0, male: 3, other: 0, foldedLevels: ["Board", "N-3"] },
      ],
    });

    expect(folded.thinnest?.level).toBe("C-Suite");
  });

  it("scales the pyramid to the widest wing so bars carry headcount, not share", () => {
    expect(stats.widest).toBe(36);
  });

  it("counts a third gender without putting it in either wing", () => {
    const n1 = stats.levels.find((level) => level.level === "N-1");

    expect(n1).toMatchObject({ female: 13, male: 22, other: 3, recorded: 38 });
    expect(stats.other).toBe(3);
    expect(stats.female + stats.male + stats.other).toBe(stats.recorded);
  });

  it("reports a mandate nobody has recorded as unmeasured rather than as all-male", () => {
    const untouched = genderStats({
      ...SAMPLE_REPORT.diversity,
      genderByLevel: [],
      genderRecorded: { female: 0, male: 0, other: 0 },
      genderUnrecorded: 116,
    });

    expect(untouched.recorded).toBe(0);
    expect(untouched.thinnest).toBeNull();
    expect(untouched.femalePct).toBe(0);
  });

  it("counts no gender at no level when the server held that group back", () => {
    expect(genderStats({ ...SAMPLE_REPORT.diversity, genderWithoutLevel: null }).recordedWithoutLevel).toBe(0);
  });
});
