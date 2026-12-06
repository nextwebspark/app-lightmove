import { describe, expect, it } from "vitest";
import type { PoolRow } from "../api/types";
import { warnsOfNoConsent, withoutConsentOf } from "./consentStanding";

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
