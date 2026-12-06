import { describe, expect, it } from "vitest";
import { consentAskPreview, withArticle } from "./consentPreview";

describe("withArticle", () => {
  it.each([
    ["Chief Financial Officer", "a Chief Financial Officer"],
    ["Operations Director", "an Operations Director"],
    ["Interim CFO", "an Interim CFO"],
    ["HR Director", "an HR Director"],
    ["CFO", "a CFO"],
    ["MD Europe", "an MD Europe"],
    ["Unit Head", "a Unit Head"],
    ["European Sales Lead", "a European Sales Lead"],
    ["  Engineering Manager ", "an Engineering Manager"],
  ])("%s reads %s, as IndefiniteArticle does", (title, expected) => {
    expect(withArticle(title)).toBe(expected);
  });

});

describe("the Ask by email preview", () => {
  const ask = (roleTitle: string | null) =>
    consentAskPreview({
      firm: "Meridian",
      firstName: "Noor",
      sourcePhrase: "LinkedIn",
      roleTitle,
      months: 36,
      linkUntil: "5 Jan 2027",
      noticeUrl: "https://meridian.example/privacy",
      replyTo: "privacy@meridian.example",
    });

  it("about a named role, offers three answers and never names the client", () => {
    const preview = ask("Operations Director");
    expect(preview.subject).toBe("May we consider you for an Operations Director role?");
    expect(preview.covers[0]).toContain("share your profile with a confidential client");
    expect(preview.covers[1]).toContain("on file for 36 months");
    expect(preview.answers).toEqual([
      "Yes – this role and future roles",
      "Yes – this role only",
      "No – please don't contact me",
    ]);
  });

  it("with no role named, asks about future roles only: Yes or No", () => {
    const preview = ask(null);
    expect(preview.subject).toBe("Meridian would like your permission");
    expect(preview.covers).toEqual([
      "We would keep your details on file for 36 months and contact you about other roles that may suit you.",
    ]);
    expect(preview.answers).toEqual(["Yes – keep me for future roles", "No – please don't contact me"]);
  });
});
