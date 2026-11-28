import { describe, expect, it } from "vitest";
import { aDraftedReport } from "../test/reportFixtures";
import type { DraftField } from "../api/types";
import {
  chipOf,
  currentPackageOf,
  expectedPackageOf,
  isAwaitingValue,
  payloadOf,
  stateOf,
  valueOf,
} from "./reportDraft";

const report = aDraftedReport();
const fieldOf = (key: DraftField["key"]) => report.draft!.fields.find((field) => field.key === key) as DraftField;
const notice = fieldOf("noticePeriod");

describe("reportDraft", () => {
  it("shows a disagreement's choices only until a value is picked or begun, so clearing a value keeps its input", () => {
    expect(stateOf(notice, undefined)).toBe("unsettled");
    expect(stateOf(notice, { picked: 1 })).toBe("set");
    expect(valueOf(notice, { picked: 1 })).toBe("2 months, negotiable");
    expect(stateOf(notice, { value: "" })).toBe("empty");
    expect(stateOf(notice, { value: "Ten weeks" })).toBe("set");
  });

  it("holds Create on a disagreement while its value is blank, picked or written, but never on a settled part", () => {
    expect(isAwaitingValue(notice, undefined)).toBe(true);
    expect(isAwaitingValue(notice, { value: "  " })).toBe(true);
    expect(isAwaitingValue(notice, { picked: 0 })).toBe(false);
    expect(isAwaitingValue(notice, { value: "Ten weeks" })).toBe(false);
    expect(isAwaitingValue(fieldOf("mobility"), { value: "" })).toBe(false);
  });

  it("sends only what the researcher touched, and a list whole once any entry of it changed", () => {
    expect(payloadOf(report, {}, {})).toEqual({ version: 3, fields: [] });
    expect(
      payloadOf(
        report,
        { noticePeriod: { picked: 1 }, mobility: { value: "Open to Riyadh" } },
        { career: { 0: "CFO · 2019" } },
      ),
    ).toEqual({
      version: 3,
      fields: [
        { key: "noticePeriod", picked: 1 },
        { key: "mobility", value: "Open to Riyadh" },
      ],
      career: [{ title: "Harbourline Holdings", text: "CFO · 2019" }],
    });
  });

  it("names a call's chip by its day, and a value waiting on the researcher by what it needs", () => {
    expect(chipOf("call", "Call · 14 Nov 2026, 12:40", "set").label).toBe("Call · 14 Nov 2026");
    expect(chipOf("ai", null, "set")).toEqual({ label: "AI wrote", tone: "inferred", ai: true });
    expect(chipOf("record", null, "empty").label).toBe("Needs input");
    expect(chipOf("record", null, "unsettled").label).toBe("Pick one");
  });

  it("reads the package as the record holds it, leaving out what is not recorded", () => {
    const pay = {
      currency: "AED",
      baseSalary: 1_450_000,
      bonus: 580_000,
      allowances: null,
      longTermIncentive: null,
      noticePeriod: null,
      allowanceLines: [],
      longTermIncentiveTypes: [],
      expectations: {
        expectedBaseSalary: 1_700_000,
        expectedTotalPackage: 4_000_000,
        expectedPackageNote: null,
        mobility: null,
        mobilityNote: null,
        availableFrom: null,
      },
    };
    expect(currentPackageOf(pay)).toBe("AED 2,030,000 — base 1,450,000 · bonus 580,000");
    expect(expectedPackageOf(pay)).toBe("AED 4,000,000 total (base 1,700,000)");
    expect(currentPackageOf({ ...pay, baseSalary: null, bonus: null })).toBeNull();
    expect(expectedPackageOf({ ...pay, expectations: null })).toBeNull();
  });
});
