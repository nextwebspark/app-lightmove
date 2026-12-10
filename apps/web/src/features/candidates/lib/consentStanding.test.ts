import { describe, expect, it } from "vitest";
import type { PoolRow } from "../api/types";
import { lacksConsentForNewPosition, withoutConsentOf } from "./consentStanding";

describe("the no-consent warning on Add to position (#1476)", () => {
  it("warns of no consent, an unanswered ask and a yes for other roles; never of a yes for all roles", () => {
    expect(lacksConsentForNewPosition("no_consent")).toBe(true);
    expect(lacksConsentForNewPosition("asked")).toBe(true);
    expect(lacksConsentForNewPosition("for_a_position")).toBe(true);
    expect(lacksConsentForNewPosition("keep_on_file")).toBe(false);
    expect(lacksConsentForNewPosition("do_not_contact")).toBe(false);
    expect(lacksConsentForNewPosition(null)).toBe(false);
  });

  it("counts only the selected rows it applies to, leaving out anyone already on the position", () => {
    const row = (personId: string, consentTone: PoolRow["consentTone"], on: string[] = []) =>
      ({ personId, consentTone, positions: on.map((projectId) => ({ projectId })) }) as PoolRow;
    const rows = [
      row("a", "no_consent"),
      row("b", "keep_on_file"),
      row("c", "do_not_contact"),
      row("d", "asked"),
      row("e", "for_a_position", ["p1"]),
    ];
    expect(withoutConsentOf(rows, { a: true, b: true, c: true }, "p2")).toBe(1);
    expect(withoutConsentOf(rows, { a: true, d: true }, "p2")).toBe(2);
    expect(withoutConsentOf(rows, { b: true }, "p2")).toBe(0);
    expect(withoutConsentOf(rows, { e: true }, "p2")).toBe(1);
    expect(withoutConsentOf(rows, { e: true }, "p1")).toBe(0);
  });
});
