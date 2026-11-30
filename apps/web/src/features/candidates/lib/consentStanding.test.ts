import { describe, expect, it } from "vitest";
import { standingLineOf } from "./consentStanding";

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
