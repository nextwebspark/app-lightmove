import { AI_DISCLOSURE } from "./aiDisclosure";
import type { PrivacyJurisdiction } from "../../candidates/api/candidatePrivacyApi";
import type { HostedPrivacyNotice } from "../api/privacyPageApi";

/**
 * Uncava's standard privacy notice for candidates (`PrivacyNotice.dc.html`, `docs/gdpr/hosted-privacy-notice.md`): the
 * Art. 14 notice a firm uses until it links its own, spoken by the firm as controller and filled from its Candidate
 * privacy settings. Draft wording for counsel's review. A change to these words is a new edition, which
 * `hostedNoticeEdition.test.ts` enforces: every person told records which text they read.
 */
export interface NoticeSection {
  id: string;
  heading: string;
  paragraphs: string[];
  bullets?: string[];
  after?: string[];
}

const LAW_OF: Record<PrivacyJurisdiction, string | null> = {
  eu: "the EU General Data Protection Regulation (GDPR)",
  uk: "the UK GDPR and the Data Protection Act 2018",
  uae: "the UAE Personal Data Protection Law (Federal Decree-Law No. 45 of 2021)",
  uae_difc: "the DIFC Data Protection Law (DIFC Law No. 5 of 2020)",
  uae_adgm: "the ADGM Data Protection Regulations 2021",
  ksa: "the Saudi Personal Data Protection Law",
  qatar: "Qatar's Law No. 13 of 2016 on Personal Data Privacy Protection",
  other: null,
};

const AUTHORITY_OF: Record<PrivacyJurisdiction, string> = {
  eu: "the data protection authority in the EU country where you live or work, or where you think the problem arose",
  uk: "the Information Commissioner's Office (ico.org.uk)",
  uae: "the UAE Data Office",
  uae_difc: "the DIFC Commissioner of Data Protection",
  uae_adgm: "the ADGM Office of Data Protection",
  ksa: "the Saudi Data & AI Authority (SDAIA)",
  qatar: "the National Data Privacy Office of Qatar's National Cyber Security Agency",
  other: "the data protection authority where you live",
};

export function authorityOf(jurisdiction: PrivacyJurisdiction | null): string {
  return AUTHORITY_OF[jurisdiction ?? "other"];
}

function rolesPhrase(notice: HostedPrivacyNotice): string {
  return notice.agency ? "senior roles our clients ask us to fill" : "senior roles in our organisation";
}

function joinWithOr(items: string[]): string {
  if (items.length <= 1) return items.join("");
  return `${items.slice(0, -1).join(", ")} or ${items[items.length - 1]}`;
}

function consentPurposes(notice: HostedPrivacyNotice): string[] {
  const purposes: string[] = [];
  if (notice.keepOnFile) purposes.push("keep your details on file for future roles");
  if (notice.shareWithClient) {
    purposes.push(
      notice.agency
        ? "show your profile to the company hiring for a role"
        : "show your profile to the hiring manager for a role",
    );
  }
  if (notice.marketing) purposes.push("send you news about roles and our work");
  return purposes;
}

function whoWeAre(notice: HostedPrivacyNotice): NoticeSection {
  const law = LAW_OF[notice.jurisdiction ?? "other"];
  const paragraphs = [
    `${notice.firmName} is responsible for your personal data as its controller.` +
      (law ? ` We handle it under ${law}, and any other law that applies to you.` : ""),
    notice.privacyContactEmail
      ? `For anything about your data, including to reach our data protection officer if we have appointed one, write to ${notice.privacyContactEmail}.`
      : "For anything about your data, reply to any email we have sent you.",
  ];
  return { id: "who", heading: "Who is responsible for your data", paragraphs };
}

function whatWeHold(): NoticeSection {
  return {
    id: "what",
    heading: "What we hold about you",
    paragraphs: [],
    bullets: [
      "Your name, current and past roles and employers, education, location, and links to your professional profiles.",
      "Your contact details, such as email addresses and phone numbers.",
      "What our team learns and writes about you: notes, documents such as your CV, and assessments of how well you fit a role.",
      "Your pay, package and expectations, where you share them with us.",
      "Where it is relevant to a role and the law allows it: your citizenship, whether you are a national of the country where the role is, and your gender. We never use AI to guess these.",
      "Our emails and meetings with you and, where a call with you is recorded, its transcript and notes.",
      "A record of your choices: when we told you about this notice, what you asked us, and what you agreed to.",
    ],
  };
}

function whereItComesFrom(): NoticeSection {
  return {
    id: "sources",
    heading: "Where it comes from",
    paragraphs: ["We collect your details from:"],
    bullets: [
      "your public professional profiles, such as LinkedIn;",
      "your employer's website and other published sources;",
      "professional data providers we use;",
      "people who recommend you; and",
      "you, when we are in touch.",
    ],
    after: ["Our first email to you says where your details came from."],
  };
}

function whyWeUseIt(notice: HostedPrivacyNotice): NoticeSection {
  return {
    id: "why",
    heading: "Why we use it",
    paragraphs: [],
    bullets: [
      `To find people who may suit ${rolesPhrase(notice)}, and to judge how well they fit.`,
      "To contact you about those roles, and to keep a record of what we discussed.",
      "To consider you for suitable roles in future, for as long as this notice says below.",
      "To keep to your choices, for example not to contact you again, and to meet our legal obligations.",
    ],
  };
}

function legalBasis(notice: HostedPrivacyNotice): NoticeSection {
  const paragraphs: string[] = [];
  switch (notice.lawfulBasis) {
    case "legitimate_interest":
      paragraphs.push(
        "We rely on our legitimate interests in finding and approaching suitable people for senior roles. We have weighed these interests against your interests and rights: we keep to what a search needs, we tell you when we first contact you, and you can object at any time, after which we stop contacting you.",
      );
      break;
    case "consent":
      paragraphs.push(
        "We rely on your consent. You can withdraw it at any time, and doing so does not affect what we did before you withdrew it.",
      );
      break;
    case "contract":
      paragraphs.push(
        "We rely on the need to take steps you ask of us before entering into a contract with you, or to perform a contract with you.",
      );
      break;
  }
  const purposes = notice.trackConsent ? consentPurposes(notice) : [];
  if (purposes.length > 0) {
    paragraphs.push(
      `We also ask for your consent before we ${joinWithOr(purposes)}. You can give or withdraw it at any time, from the link in our emails.`,
    );
  }
  paragraphs.push(
    "Where the law requires us to keep a record, such as of a request you make, we rely on that legal obligation.",
  );
  return { id: "basis", heading: "Our legal basis", paragraphs };
}

function whoSeesIt(notice: HostedPrivacyNotice): NoticeSection {
  const sharedWithClient = notice.trackConsent && notice.shareWithClient;
  const hiring = notice.agency
    ? sharedWithClient
      ? "The company hiring for a role we consider you for, when we put you forward and only once you have agreed."
      : "The company hiring for a role we consider you for, when we put you forward. If you tell us not to share your details with a client, we won't."
    : sharedWithClient
      ? "The hiring manager in our organisation for a role we consider you for, once you have agreed."
      : "The hiring manager in our organisation for a role we consider you for.";
  return {
    id: "recipients",
    heading: "Who sees it",
    paragraphs: [],
    bullets: [
      "Members of our team who work on searches.",
      hiring,
      "Our service providers, who act only on our instructions: Uncava, the recruitment software we use, and the providers it relies on for hosting, email, AI and professional data.",
      "Courts, regulators and professional advisers, where the law requires it or to establish, exercise or defend legal claims.",
    ],
    after: ["We do not sell your personal data."],
  };
}

function transfers(): NoticeSection {
  return {
    id: "transfers",
    heading: "Transfers to other countries",
    paragraphs: [
      "Some of our service providers handle data outside the country where you live, including in the United States. When they do, we rely on the safeguards the law requires, such as a decision that the country protects data adequately, or standard contractual clauses approved for the purpose. Write to us for a copy of the safeguards.",
    ],
  };
}

function ai(): NoticeSection {
  return {
    id: "ai",
    heading: "How we use AI",
    paragraphs: [
      AI_DISCLOSURE,
      "No decision that has a legal or similarly significant effect on you is made by automated means alone.",
    ],
  };
}

function howLong(notice: HostedPrivacyNotice): NoticeSection {
  const paragraphs = [
    notice.retentionMonths === null
      ? "We keep your details while they help us consider you for suitable roles, or until you ask us to delete them."
      : `We keep your details while you are part of a search. When nobody has worked on your record for ${notice.retentionMonths} months and you are not part of any open search, we review it and delete it unless there is still a good reason to keep it.`,
  ];
  if (notice.trackConsent && notice.keepOnFile) {
    paragraphs.push(
      `If you agree to us keeping your details for future roles, we keep them for ${notice.keepOnFileMonths} months from when you agree, and ask you again before that ends.`,
    );
  }
  paragraphs.push("If you ask us not to contact you, we keep only what we need to make sure we don't.");
  return { id: "retention", heading: "How long we keep it", paragraphs };
}

function yourRights(notice: HostedPrivacyNotice): NoticeSection {
  const write = notice.privacyContactEmail
    ? `write to ${notice.privacyContactEmail} or use the link at the end of any email we send you`
    : "use the link at the end of any email we send you, or reply to it";
  return {
    id: "rights",
    heading: "Your rights",
    paragraphs: ["Depending on the law that applies to you, you can ask us to:"],
    bullets: [
      "give you a copy of your data and tell you how we use it;",
      "correct data that is wrong or incomplete;",
      "delete your data;",
      "restrict how we use it while a question about it is settled;",
      "stop using it and stop contacting you: you can object at any time;",
      "give you, or another organisation, a copy of data you gave us, where we rely on your consent or a contract; and",
      "withdraw any consent you gave.",
    ],
    after: [
      `To use any of these rights, ${write}. We answer within one month, and there is normally no charge.`,
      `You can also complain to ${authorityOf(notice.jurisdiction)}. We would welcome the chance to put things right first.`,
    ],
  };
}

function changes(): NoticeSection {
  return {
    id: "changes",
    heading: "Changes to this notice",
    paragraphs: [
      "We review this notice from time to time, and the date below shows when it last changed. If we change how we use your data in a way that matters to you, we will tell you.",
    ],
  };
}

export function noticeIntroOf(notice: HostedPrivacyNotice): string {
  return `${notice.firmName} finds and approaches experienced people for ${rolesPhrase(notice)}. This notice explains what personal data we hold about people we may approach, or have approached, about a role; why we hold it; and the choices you have.`;
}

export function hostedNoticeSections(notice: HostedPrivacyNotice): NoticeSection[] {
  return [
    whoWeAre(notice),
    whatWeHold(),
    whereItComesFrom(),
    whyWeUseIt(notice),
    legalBasis(notice),
    whoSeesIt(notice),
    transfers(),
    ai(),
    howLong(notice),
    yourRights(notice),
    changes(),
  ];
}
