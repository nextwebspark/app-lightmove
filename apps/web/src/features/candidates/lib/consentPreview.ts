import type { ConsentRequestSkipReason } from "../api/types";
import { skipReasonLabel } from "./candidatePrivacy";

/**
 * The consent request email (V280) word for word with `EmailTemplates.buildConsentRequestEmail` and `ConsentWording`,
 * so the Ask by email preview never promises what the email does not say.
 */

const SKIPS: Record<ConsentRequestSkipReason, string> = {
  no_email: skipReasonLabel("no_email"),
  do_not_contact: skipReasonLabel("do_not_contact"),
  processing_restricted: skipReasonLabel("processing_restricted"),
  suppressed: skipReasonLabel("suppressed"),
  already_given: "Already agreed to all roles",
  recently_asked: "Asked or declined in the last 14 days",
  daily_cap: "Over today's limit",
};

export function consentSkipLabel(reason: ConsentRequestSkipReason): string {
  return SKIPS[reason];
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

export interface ConsentAskPreview {
  subject: string;
  /** Before "What a yes means:". */
  opening: string[];
  covers: string[];
  choice: string;
  /** One button per answer, broadest first, none pre-selected. */
  answers: string[];
  close: string;
}

/** `ConsentWording.futureRolesSentenceOf`. */
export function futureRolesSentenceOf(months: number): string {
  return `We would keep your details on file for ${months} months and contact you about other roles that may suit you.`;
}

/** `ConsentWording.thisRoleSentenceOf`; the request never names the client, so it says "a confidential client". */
export function thisRoleSentenceOf(roleTitle: string): string {
  return `We would consider you for ${withArticle(roleTitle)} role and share your profile with a confidential client for it, while the search is open and for 12 months after it closes.`;
}

/** The request about a named role, or about future roles when `roleTitle` is null (always so for a selection). */
export function consentAskPreview({
  firm,
  firstName,
  sourcePhrase,
  roleTitle,
  months,
  linkUntil,
  noticeUrl,
  replyTo,
}: {
  firm: string;
  firstName: string;
  sourcePhrase: string;
  roleTitle: string | null;
  months: number;
  linkUntil: string;
  noticeUrl: string;
  replyTo: string;
}): ConsentAskPreview {
  const futureRoles = futureRolesSentenceOf(months);
  return {
    subject: roleTitle ? `May we consider you for ${withArticle(roleTitle)} role?` : `${firm} would like your permission`,
    opening: [
      `Dear ${firstName},`,
      `${firm} holds some of your professional details, which came from ${sourcePhrase}.`,
      roleTitle
        ? `We're searching for ${withArticle(roleTitle)} and think your experience fits. We'd like to know whether we may consider you.`
        : "We'd like to keep you in mind for future roles, if you agree.",
    ],
    covers: roleTitle ? [`This role: ${thisRoleSentenceOf(roleTitle)}`, `Future roles as well: ${futureRoles}`] : [futureRoles],
    choice:
      "It's your choice, and a no is as easy as a yes: if you say no, we won't contact you again. You can change your mind at any time. If you don't answer, nothing changes.",
    answers: roleTitle
      ? ["Yes – this role and future roles", "Yes – this role only", "No – please don't contact me"]
      : ["Yes – keep me for future roles", "No – please don't contact me"],
    close: `This link works until ${linkUntil}. Our privacy notice at ${noticeUrl} explains how we use your details. Questions go to ${replyTo}, or reply to this email.`,
  };
}
