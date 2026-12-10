import { describe, expect, it } from "vitest";
import { AI_DISCLOSURE } from "./aiDisclosure";
import { authorityOf, hostedNoticeSections, noticeIntroOf, type NoticeSection } from "./hostedNoticeCopy";
import { STANDARD_NOTICE } from "./hostedNoticeFixtures";

function textOf(sections: NoticeSection[], id: string): string {
  const section = sections.find((candidate) => candidate.id === id);
  if (!section) throw new Error(`no section ${id}`);
  return [...section.paragraphs, ...(section.bullets ?? []), ...(section.after ?? [])].join("\n");
}

describe("hostedNoticeSections", () => {
  it("covers every Art. 14 element in the firm's name", () => {
    const sections = hostedNoticeSections(STANDARD_NOTICE);

    expect(sections.map((section) => section.id)).toEqual([
      "who",
      "what",
      "sources",
      "why",
      "basis",
      "recipients",
      "transfers",
      "ai",
      "retention",
      "rights",
      "changes",
    ]);
    expect(textOf(sections, "who")).toContain(
      "Meridian Search Partners FZ-LLC is responsible for your personal data as its controller. We handle it under the EU General Data Protection Regulation (GDPR)",
    );
    expect(textOf(sections, "who")).toContain("write to privacy@meridian.example");
    expect(textOf(sections, "basis")).toContain("legitimate interests");
    expect(textOf(sections, "basis")).toContain("you can object at any time");
    expect(textOf(sections, "ai")).toContain(AI_DISCLOSURE);
    expect(textOf(sections, "retention")).toContain("for 24 months");
    expect(textOf(sections, "rights")).toContain("within one month");
    expect(textOf(sections, "rights")).toContain(authorityOf("eu"));
    expect(noticeIntroOf(STANDARD_NOTICE)).toContain("senior roles our clients ask us to fill");
  });

  it("speaks as a company hiring for itself, under the law and authority of its jurisdiction", () => {
    const sections = hostedNoticeSections({ ...STANDARD_NOTICE, agency: false, jurisdiction: "uk" });

    expect(noticeIntroOf({ ...STANDARD_NOTICE, agency: false })).toContain("senior roles in our organisation");
    expect(textOf(sections, "who")).toContain("the UK GDPR and the Data Protection Act 2018");
    expect(textOf(sections, "recipients")).toContain("The hiring manager in our organisation");
    expect(textOf(sections, "rights")).toContain("Information Commissioner's Office");
  });

  it("names no law it cannot know, and sends people to reply where there is no privacy address", () => {
    const sections = hostedNoticeSections({ ...STANDARD_NOTICE, jurisdiction: null, privacyContactEmail: null });

    expect(textOf(sections, "who")).not.toContain("We handle it under");
    expect(textOf(sections, "who")).toContain("reply to any email we have sent you");
    expect(textOf(sections, "rights")).toContain("the data protection authority where you live");
  });

  it("asks consent for the purposes the firm tracks, and says how long kept-on-file lasts", () => {
    const sections = hostedNoticeSections({
      ...STANDARD_NOTICE,
      trackConsent: true,
      keepOnFileMonths: 36,
      marketing: true,
    });

    expect(textOf(sections, "basis")).toContain(
      "We also ask for your consent before we keep your details on file for future roles, show your profile to the company hiring for a role or send you news about roles and our work.",
    );
    expect(textOf(sections, "recipients")).toContain("only once you have agreed");
    expect(textOf(sections, "retention")).toContain("we keep them for 36 months from when you agree");
  });

  it("says records are kept until asked when the firm sets no review period", () => {
    const sections = hostedNoticeSections({ ...STANDARD_NOTICE, retentionMonths: null });

    expect(textOf(sections, "retention")).toContain("or until you ask us to delete them");
  });
});
