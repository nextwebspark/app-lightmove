import { describe, expect, it } from "vitest";
import {
  erasedToast,
  lastActivityPhrase,
  linkedinProfileProblem,
  namesSentence,
  neverContactedErasedToast,
  retentionNote,
  typedCountMatches,
} from "./dataRetention";

describe("dataRetention", () => {
  it("names one, two or many people as a sentence", () => {
    expect(namesSentence(["Dina"])).toBe("Dina");
    expect(namesSentence(["Dina", "Karim"])).toBe("Dina and Karim");
    expect(namesSentence(["Dina", "Karim", "Rami"])).toBe("Dina, Karim and Rami");
  });

  it("says who a delete left behind, and why", () => {
    expect(erasedToast({ erased: 2, noLongerDue: 0, sendInFlight: 0 })).toBe("2 candidates deleted permanently");
    expect(erasedToast({ erased: 0, noLongerDue: 1, sendInFlight: 2 })).toBe(
      "0 candidates deleted permanently · 1 person no longer due, 2 people still being emailed kept",
    );
  });

  it("phrases a period, never, and a last activity it does not know", () => {
    expect(retentionNote(24)).toBe("Nobody is deleted without your review.");
    expect(retentionNote(null)).toContain("Retention is off");
    expect(lastActivityPhrase(null)).toBe("Added");
    expect(lastActivityPhrase("ASSESSMENT_REVIEWED")).toBe("Record updated");
  });

  it("takes a member profile link with or without its scheme", () => {
    expect(linkedinProfileProblem("")).toBeNull();
    expect(linkedinProfileProblem("https://www.linkedin.com/in/rami-saleh/")).toBeNull();
    expect(linkedinProfileProblem("linkedin.com/in/rami-saleh")).toBeNull();
    expect(linkedinProfileProblem("linkedin.com/company/acme")).not.toBeNull();
  });

  it("accepts only the exact number typed back before a bulk delete", () => {
    expect(typedCountMatches(37, "37")).toBe(true);
    expect(typedCountMatches(1200, " 1,200 ")).toBe(true);
    expect(typedCountMatches(37, "36")).toBe(false);
    expect(typedCountMatches(37, "")).toBe(false);
    expect(typedCountMatches(37, "37 people")).toBe(false);
  });

  it("says who a never-contacted delete left behind, and why", () => {
    expect(neverContactedErasedToast({ erased: 2, sendInFlight: 0, remaining: 0 })).toBe("2 candidates deleted permanently");
    expect(neverContactedErasedToast({ erased: 1, sendInFlight: 1, remaining: 4 })).toBe(
      "1 candidate deleted permanently · 1 person still being emailed, kept, 4 people still match",
    );
  });
});
