import { describe, expect, it } from "vitest";
import type { CandidateCompensation, CandidateMoveExpectations } from "../api/types";
import { compensationFoldSummary } from "./profileFolds";

const UNASKED: CandidateMoveExpectations = {
  expectedBaseSalary: null,
  expectedTotalPackage: null,
  expectedPackageNote: null,
  mobility: null,
  mobilityNote: null,
  availableFrom: null,
};

const NOTHING: CandidateCompensation = {
  currency: "AED",
  baseSalary: null,
  bonus: null,
  allowances: null,
  longTermIncentive: null,
  noticePeriod: null,
  allowanceLines: [],
  longTermIncentiveTypes: [],
  expectations: UNASKED,
};

describe("compensationFoldSummary", () => {
  it("folds to the base and the notice period, the two a consultant asks first", () => {
    expect(
      compensationFoldSummary({
        ...NOTHING,
        baseSalary: 1_500_000,
        noticePeriod: "3 months",
        expectations: { ...UNASKED, expectedTotalPackage: 4_000_000 },
      }),
    ).toBe("AED 1,500,000 · Notice: 3 months");
  });

  it("folds a record holding only what a move would take to that, never to nothing on file", () => {
    expect(
      compensationFoldSummary({
        ...NOTHING,
        expectations: { ...UNASKED, expectedTotalPackage: 4_000_000, availableFrom: "Jan 2027" },
      }),
    ).toBe("Expected: AED 4,000,000 total · Available from Jan 2027");
    expect(
      compensationFoldSummary({ ...NOTHING, expectations: { ...UNASKED, mobility: "none" } }),
    ).toBe("Not open to relocating");
  });

  it("is nothing when nobody has asked, or the read carried no expectations", () => {
    expect(compensationFoldSummary(NOTHING)).toBeNull();
    expect(compensationFoldSummary({ ...NOTHING, expectations: null })).toBeNull();
  });
});
