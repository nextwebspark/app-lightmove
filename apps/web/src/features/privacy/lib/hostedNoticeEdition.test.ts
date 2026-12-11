import { describe, expect, it } from "vitest";
import type { HostedPrivacyNotice } from "../api/privacyPageApi";
import type { PrivacyJurisdiction } from "../../candidates/api/candidatePrivacyApi";
import { hostedNoticeSections, noticeIntroOf } from "./hostedNoticeCopy";

interface PublishedEdition {
  edition: string;
  publishedOn: string;
  fingerprint: string;
}

/** Its own, not the shared fixture: a change to another test's data must not read as new words. */
const FIRM: HostedPrivacyNotice = {
  firmName: "Example Search Partners",
  privacyContactEmail: "privacy@firm.example",
  agency: true,
  jurisdiction: "eu",
  lawfulBasis: "legitimate_interest",
  trackConsent: false,
  keepOnFile: true,
  keepOnFileMonths: 24,
  shareWithClient: true,
  marketing: false,
  retentionMonths: 24,
  edition: "edition",
  updatedOn: "2026-12-10",
  uncavaNoticeUrl: "https://uncava.example/executive-privacy",
};

const JURISDICTIONS: (PrivacyJurisdiction | null)[] = [
  "eu",
  "uk",
  "uae",
  "uae_difc",
  "uae_adgm",
  "ksa",
  "qatar",
  "other",
  null,
];
const BASES: HostedPrivacyNotice["lawfulBasis"][] = ["legitimate_interest", "consent", "contract"];
const SWITCHES = [true, false];

function everyNotice(): HostedPrivacyNotice[] {
  const notices: HostedPrivacyNotice[] = [];
  for (const jurisdiction of JURISDICTIONS)
    for (const lawfulBasis of BASES)
      for (const agency of SWITCHES)
        for (const trackConsent of SWITCHES)
          for (const keepOnFile of SWITCHES)
            for (const shareWithClient of SWITCHES)
              for (const marketing of SWITCHES)
                for (const retentionMonths of [24, null])
                  for (const privacyContactEmail of [FIRM.privacyContactEmail, null])
                    notices.push({
                      ...FIRM,
                      jurisdiction,
                      lawfulBasis,
                      agency,
                      trackConsent,
                      keepOnFile,
                      shareWithClient,
                      marketing,
                      retentionMonths,
                      privacyContactEmail,
                    });
  return notices;
}

async function readEditions(): Promise<PublishedEdition[]> {
  // The API's StandardNoticeEditionTest reads the same file, relative to apps/web where vitest runs.
  const fs = (await import(/* @vite-ignore */ `node:${"fs"}`)) as {
    readFileSync: (path: string, encoding: "utf8") => string;
  };
  return JSON.parse(
    fs.readFileSync("../api/src/test/resources/standard-notice-editions.json", "utf8"),
  ) as PublishedEdition[];
}

async function fingerprintOf(text: string): Promise<string> {
  const crypto = (await import(/* @vite-ignore */ `node:${"crypto"}`)) as {
    createHash: (algorithm: string) => { update: (text: string) => { digest: (encoding: "hex") => string } };
  };
  return crypto.createHash("sha256").update(text).digest("hex");
}

describe("the standard notice's edition", () => {
  it("is the one its words were published under, so nobody is recorded as told under a text they never saw", async () => {
    const editions = await readEditions();
    const words = JSON.stringify(everyNotice().map((notice) => [noticeIntroOf(notice), hostedNoticeSections(notice)]));

    expect(
      await fingerprintOf(words),
      "The standard notice's words changed, which makes a new edition: append one to " +
        "apps/api/src/test/resources/standard-notice-editions.json with this fingerprint, and set " +
        "StandardNoticeEdition.CURRENT and PUBLISHED_ON to it. Never edit a published edition.",
    ).toBe(editions[editions.length - 1].fingerprint);
  });

  it("never reuses an edition's name or words", async () => {
    const editions = await readEditions();

    expect(new Set(editions.map((published) => published.edition)).size).toBe(editions.length);
    expect(new Set(editions.map((published) => published.fingerprint)).size).toBe(editions.length);
  });
});
