import type {
  ConsentChannel,
  ConsentPurpose,
  ConsentRequestSkipReason,
  PersonConsent,
} from "../api/types";
import { skipReasonLabel } from "./candidatePrivacy";
import { candidatesWording } from "../wording";

/**
 * The words the Candidates screens use for consent requests (#1267), as `Candidates.dc.html` draws them, and the request
 * email word for word with `EmailTemplates.buildConsentRequestEmail` and `ConsentWording.askingOf`, so the preview
 * never promises what the email does not say.
 */

/** The purposes a person is asked about from the Candidates screens; a share is asked from its position. */
export const PERSONAL_PURPOSES = ["keep_on_file", "marketing"] as const satisfies readonly ConsentPurpose[];
export type PersonalPurpose = (typeof PERSONAL_PURPOSES)[number];

const ROW_LABELS: Record<ConsentPurpose, string> = {
  keep_on_file: "Keep on file",
  mandate: "Considered for",
  share_with_client: "Share with client",
  marketing: "Career and market updates",
};

/** The ways a colleague says an answer came (#1474), as Record an answer offers them. */
export const CONSENT_CHANNELS: readonly { value: Exclude<ConsentChannel, "privacy_page">; label: string }[] = [
  { value: "phone", label: "Phone call" },
  { value: "email", label: "Email" },
  { value: "meeting", label: "Meeting" },
  { value: "message", label: "Message" },
  { value: "in_writing", label: "In writing" },
];

const CHANNEL_LABELS: Record<ConsentChannel, string> = {
  privacy_page: "Their privacy page",
  phone: "Phone call",
  email: "Email",
  meeting: "Meeting",
  message: "Message",
  in_writing: "In writing",
};

/**
 * The proof line under an answered row (#1474): the hour for an answer recorded by hand, how it came, what proves it,
 * and the notice version, marked older when a newer one is in force. Empty for a row nobody answered.
 */
export function consentProofOf(
  consent: PersonConsent | null,
  time: (instant: string) => string,
  currentNoticeVersion: string | null,
): string {
  if (!consent || !consent.answeredAt || consent.status === "requested" || consent.status === "expired") return "";
  const parts = [
    consent.answeredVia === "by_hand" ? time(consent.answeredAt) : "",
    consent.channel && consent.channel !== "privacy_page" ? CHANNEL_LABELS[consent.channel] : "",
    consent.evidenceText
      ? `“${consent.evidenceText}”`
      : consent.evidenceDocumentId
        ? "a file in their documents"
        : consent.answeredVia === "by_hand"
          ? "no evidence attached"
          : "",
    consent.noticeVersion
      ? `notice ${consent.noticeVersion}${currentNoticeVersion && consent.noticeVersion !== currentNoticeVersion ? " (older)" : ""}`
      : "",
  ];
  return parts.filter(Boolean).join(" · ");
}

function consentRowLabel(purpose: ConsentPurpose): string {
  return ROW_LABELS[purpose];
}

export type ConsentTone = "idle" | "asked" | "given" | "refused" | "ended";

export interface ConsentRow {
  label: string;
  pill: string;
  tone: ConsentTone;
  line: string;
}

/** One drawer row: its pill and the line under the label. `day` formats an instant as the app's date. */
export function consentRowOf(
  purpose: ConsentPurpose,
  consent: PersonConsent | null,
  day: (instant: string | null) => string,
): ConsentRow {
  const label = consentRowLabel(purpose);
  if (!consent) return { label, pill: "Not asked", tone: "idle", line: "Never asked" };
  const via = consent.answeredVia === "by_hand" ? "recorded by hand" : "on their privacy page";
  switch (consent.status) {
    case "requested":
      return {
        label,
        pill: "Asked",
        tone: "asked",
        line: consent.requestedByName
          ? candidatesWording.text("consentPreview.askedOnByAnswerBy", {
            askedOn: day(consent.requestedAt),
            askedBy: consent.requestedByName,
            answerBy: day(consent.requestOpenUntil),
          })
          : candidatesWording.text("consentPreview.askedOnAnswerBy", {
            askedOn: day(consent.requestedAt),
            answerBy: day(consent.requestOpenUntil),
          }),
      };
    case "given": {
      const renewing = !!consent.requestOpenUntil;
      const base = consent.validUntil
        ? candidatesWording.text("consentPreview.until", { day: day(consent.validUntil), via })
        : purpose === "mandate"
          ? candidatesWording.text("consentPreview.whileThePositionIsOpen", { via })
          : candidatesWording.text("consentPreview.since", { day: day(consent.answeredAt), via });
      return {
        label,
        pill: renewing ? "Renewal asked" : "Given",
        tone: "given",
        line: renewing ? candidatesWording.text("consentPreview.renewalAskedOn", {
          base,
          day: day(consent.requestedAt),
        }) : base,
      };
    }
    case "declined":
      return { label, pill: "Declined", tone: "refused", line: `On ${day(consent.answeredAt)} · ${via}` };
    case "withdrawn":
      return { label, pill: "Withdrawn", tone: "refused", line: `On ${day(consent.answeredAt)} · ${via}` };
    case "expired":
      return {
        label,
        pill: "Expired",
        tone: "ended",
        line:
          consent.validUntil && !consent.requestOpenUntil && consent.answeredAt
            ? candidatesWording.text("consentPreview.endedOn", { day: day(consent.validUntil) })
            : candidatesWording.text("consentPreview.askedOnNoAnswerIn", { day: day(consent.requestedAt) }),
      };
  }
}

const SKIPS: Record<ConsentRequestSkipReason, string> = {
  no_email: skipReasonLabel("no_email"),
  do_not_contact: skipReasonLabel("do_not_contact"),
  processing_restricted: skipReasonLabel("processing_restricted"),
  suppressed: skipReasonLabel("suppressed"),
  already_given: "Already agreed",
  recently_asked: "Asked or declined in the last 14 days",
  daily_cap: "Over today's limit",
};

export function consentSkipLabel(reason: ConsentRequestSkipReason): string {
  return SKIPS[reason];
}

/** The dialog's checkbox for each purpose: what is asked, and how long it lasts. */
export function askedPurposeOf(
  purpose: PersonalPurpose,
  months: number,
  renewalDaysBefore: number,
): { label: string; sub: string } {
  if (purpose === "keep_on_file") {
    return {
      label: "Keep their details on file for future roles",
      sub:
        renewalDaysBefore > 0
          ? candidatesWording.text("consentPreview.forMonthsThenAskedAgain", { months, renewalDaysBefore })
          : candidatesWording.text("consentPreview.forMonths", { months }),
    };
  }
  return {
    label: "Career and market updates",
    sub: candidatesWording.text("consentPreview.recordedOnlyUncavaSendsNo"),
  };
}

/** `ConsentWording.askingOf`: one bullet after "We'd like your permission to:". */
function askingOf(purpose: PersonalPurpose, months: number): string {
  return purpose === "keep_on_file"
    ? `keep your details on file for future roles, for ${months} months`
    : "send you career and market updates";
}

export interface ConsentRequestPreview {
  subject: string;
  intro: string;
  asking: string[];
  closing: string;
}

/** A share asked about with the request: the role, and the client by name only when the firm names it. */
export interface SharePreview {
  roleTitle: string;
  clientName: string | null;
}

const VOWEL_SOUNDING_LETTERS = "AEFHILMNORSX";
const CONSONANT_SOUNDING_STARTS = ["eu", "one", "uni", "use", "usu", "ewe"];

/** `IndefiniteArticle.before`: "a" or "an" by how the title sounds — "an Operations Director", "a Unit Head". */
export function withArticle(noun: string): string {
  const trimmed = noun.trim();
  const firstWord = trimmed.split(/[\s/-]/, 1)[0] ?? "";
  const isAcronym = firstWord.length > 1 && /^[\p{Lu}\d]+$/u.test(firstWord);
  const lower = firstWord.toLowerCase();
  const vowelSound = !firstWord
    ? false
    : isAcronym
      ? VOWEL_SOUNDING_LETTERS.includes(firstWord[0])
      : !CONSONANT_SOUNDING_STARTS.some((start) => lower.startsWith(start)) && "aeiou".includes(lower[0]);
  return `${vowelSound ? "an" : "a"} ${trimmed}`;
}

/** `ConsentWording.askingOf` for a share: "a confidential client" unless the client is named. */
export function shareAskingOf(share: SharePreview): string {
  return `share your profile with ${share.clientName ?? "a confidential client"} for ${withArticle(share.roleTitle)} role`;
}

/**
 * `EmailTemplates.buildConsentRequestEmail`'s subject and paragraphs, in order; a share asked on its own is
 * `buildShareConsentRequestEmail`'s.
 */
export function consentRequestPreview(
  firm: string,
  sourcePhrase: string,
  purposes: readonly PersonalPurpose[],
  months: number,
  share: SharePreview | null = null,
): ConsentRequestPreview {
  if (share && purposes.length === 0) {
    return {
      subject: `May we share your profile for ${withArticle(share.roleTitle)} role?`,
      intro: `${firm} is searching for ${withArticle(share.roleTitle)} for ${share.clientName ?? "a confidential client"}. We hold some of your professional details, which came from ${sourcePhrase}.`,
      asking: [],
      closing: `We think your experience fits, and we'd like your permission to share your profile with ${share.clientName ?? "the client"}. It's your choice. If you don't answer, nothing changes.`,
    };
  }
  return {
    subject: `${firm} would like your permission`,
    intro: `${firm} holds some of your professional details, which came from ${sourcePhrase}.`,
    asking: [...purposes.map((purpose) => askingOf(purpose, months)), ...(share ? [shareAskingOf(share)] : [])],
    closing: "Each is a separate choice, and you can say no to any of them. If you don't answer, nothing changes.",
  };
}
