import { describe, expect, it } from "vitest";
import type { PoolRow } from "../api/types";
import { standingLineOf, warnsOfNoConsent, withoutConsentOf } from "./consentStanding";

const day = (instant: string) => instant.slice(0, 10);

describe("standingLineOf", () => {
  it("says when the retention review lists someone, and that grey ends on a consent", () => {
    expect(standingLineOf({ tone: "no_consent", reviewFrom: "2027-04-01T12:00:00Z", heldWhileOpen: false }, day)).toBe(
      "Listed for review from 2027-04-01 unless they consent.",
    );
    expect(standingLineOf({ tone: "keep_on_file", reviewFrom: "2028-09-18T12:00:00Z", heldWhileOpen: false }, day)).toBe(
      "Listed for review from 2028-09-18.",
    );
  });

  it("holds a consent for an open position with no date, and says an objection is final", () => {
    expect(standingLineOf({ tone: "for_a_position", reviewFrom: null, heldWhileOpen: true }, day)).toBe(
      "Not listed for review while their position is open.",
    );
    expect(standingLineOf({ tone: "do_not_contact", reviewFrom: "2027-01-01T00:00:00Z", heldWhileOpen: false }, day)).toBe(
      "They objected: never contacted again.",
    );
  });
});

describe("the no-consent warning (#1476)", () => {
  it("warns of no consent and an unanswered ask, never of a consent in force or of do not contact", () => {
    expect(warnsOfNoConsent("no_consent")).toBe(true);
    expect(warnsOfNoConsent("asked")).toBe(true);
    expect(warnsOfNoConsent("keep_on_file")).toBe(false);
    expect(warnsOfNoConsent("for_a_position")).toBe(false);
    expect(warnsOfNoConsent("do_not_contact")).toBe(false);
    expect(warnsOfNoConsent(null)).toBe(false);
  });

  it("counts only the selected rows it applies to", () => {
    const row = (personId: string, consentTone: PoolRow["consentTone"]) => ({ personId, consentTone }) as PoolRow;
    const rows = [row("a", "no_consent"), row("b", "keep_on_file"), row("c", "do_not_contact"), row("d", "asked")];
    expect(withoutConsentOf(rows, { a: true, b: true, c: true })).toBe(1);
    expect(withoutConsentOf(rows, { a: true, d: true })).toBe(2);
  });
});
