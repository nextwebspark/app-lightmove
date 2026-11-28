import { describe, expect, it } from "vitest";
import { contrastOnWhite, isAccentColour, MIN_PRINT_CONTRAST, normalisedAccent } from "./accentColour";

describe("accentColour", () => {
  it("takes six hex digits with or without the #, and writes them as #RRGGBB", () => {
    expect(normalisedAccent("0f5c63")).toBe("#0F5C63");
    expect(normalisedAccent(" #1f2a37 ")).toBe("#1F2A37");
    expect(normalisedAccent("teal")).toBeNull();
    expect(normalisedAccent("#0F5C6")).toBeNull();
    expect(isAccentColour("#ABCDEF")).toBe(true);
    expect(isAccentColour("#ABCDEG")).toBe(false);
  });

  it("measures contrast against white as WCAG does, so a gold reads too light for print and teal does not", () => {
    expect(contrastOnWhite("#000000")).toBeCloseTo(21, 1);
    expect(contrastOnWhite("#FFFFFF")).toBeCloseTo(1, 5);
    expect(contrastOnWhite("#D9A93F")).toBeLessThan(MIN_PRINT_CONTRAST);
    expect(contrastOnWhite("#0F5C63")).toBeGreaterThanOrEqual(MIN_PRINT_CONTRAST);
  });
});
