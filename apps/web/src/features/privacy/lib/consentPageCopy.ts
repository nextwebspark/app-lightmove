import { withArticle } from "../../candidates/lib/consentPreview";
import type { PrivacyPageAsk, PrivacyPageChoice, PrivacyPageConsentPurpose } from "../api/privacyPageApi";

/** The consent request and manage screens' words (`Privacy.dc.html`, #1267); the firm speaks, Uncava is the software. */

/** What a request's words name: the role it is about, how long a yes lasts, and the days around it, already formatted. */
export interface ChoiceTerms {
  firm: string;
  roles: string[];
  months: number;
  /** The day a yes to future roles would keep them until. */
  keptUntil: string;
  /** A renewal's: the day they agreed, and the day it ends. */
  agreedOn: string;
  endsOn: string;
  /** The day an unanswered request closes. */
  closesOn: string;
}

/** The email's buttons word for word (`ConsentWording.choiceLabelOf`), broadest first. */
const CHOICE_LABELS: Record<PrivacyPageAsk, Partial<Record<PrivacyPageChoice, string>>> = {
  position: {
    all_roles: "Yes – this role and future roles",
    this_role: "Yes – this role only",
    declined: "No – please don't contact me",
  },
  future_roles: { all_roles: "Yes – keep me for future roles", declined: "No – please don't contact me" },
  renewal: { all_roles: "Yes, keep me", none: "Let it end" },
};

export function choiceLabelOf(ask: PrivacyPageAsk, choice: PrivacyPageChoice): string {
  return CHOICE_LABELS[ask][choice] ?? "";
}

function theRolesOf(roles: string[]): string {
  if (roles.length === 0) return "this role";
  if (roles.length === 1) return `the ${roles[0]} role`;
  return `the ${roles.slice(0, -1).join(", ")} and ${roles[roles.length - 1]} roles`;
}

function aRoleOf(roles: string[]): string {
  return roles[0] ? `${withArticle(roles[0])} role` : "a role";
}

/** A request opened with no answer picked asks its email's question. */
export function askTitleOf(ask: PrivacyPageAsk, terms: ChoiceTerms): string {
  switch (ask) {
    case "position":
      return `May we consider you for ${aRoleOf(terms.roles)}?`;
    case "future_roles":
      return "May we keep your details for future roles?";
    case "renewal":
      return renewalTitleOf(terms.endsOn);
  }
}

export function askContextOf(ask: PrivacyPageAsk, terms: ChoiceTerms): string {
  switch (ask) {
    case "position":
      return `${terms.firm} asked whether it may consider you for ${aRoleOf(terms.roles)}.`;
    case "future_roles":
      return `${terms.firm} asked whether it may keep your details for future roles.`;
    case "renewal":
      return `You agreed on ${terms.agreedOn} that ${terms.firm} may keep your details on file for future roles. That ends on ${terms.endsOn}.`;
  }
}

/** What an answer means, shown above its one Confirm. */
export function choiceMeaningOf(ask: PrivacyPageAsk, choice: PrivacyPageChoice, terms: ChoiceTerms): string {
  const { firm, months, keptUntil, endsOn } = terms;
  const role = theRolesOf(terms.roles);
  if (ask === "renewal") {
    return choice === "none"
      ? `Your consent ends on ${endsOn}, and nothing else changes. After that, ${firm} holds your details only as its privacy notice says.`
      : `${firm} keeps your details on file and may contact you about future roles for ${months} more months, until ${keptUntil}.`;
  }
  switch (choice) {
    case "declined":
      return ask === "position"
        ? `${firm} won't contact you again, about this role or any other, and won't show your profile to any client. We keep only what we need to remember not to contact you.`
        : `${firm} won't contact you again, about any role. We keep only what we need to remember not to contact you.`;
    case "this_role":
      return `${firm} may consider you for ${role} and show your profile to its client for it, while the search is open and for 12 months after it closes. Nothing beyond this role.`;
    default:
      return ask === "position"
        ? `${firm} may consider you for ${role} and show your profile to its client for it. It may also keep your details on file and contact you about future roles for ${months} months, until ${keptUntil}.`
        : `${firm} keeps your professional details on file and may contact you about suitable roles for ${months} months, until ${keptUntil}.`;
  }
}

/** What follows Confirm. Nobody who says no is emailed, and letting a renewal end sends nothing. */
export function choiceAfterOf(choice: PrivacyPageChoice): string | null {
  switch (choice) {
    case "declined":
      return "After you confirm, we won't email you again.";
    case "none":
      return null;
    default:
      return "After you confirm, we email you a copy with a link to change your answer at any time.";
  }
}

export function askSilenceOf(ask: PrivacyPageAsk, terms: ChoiceTerms): string {
  return ask === "renewal"
    ? `Opening this page records nothing; only Confirm does. If you don't answer, your consent ends on ${terms.endsOn} and nothing else changes.`
    : `Opening this page records nothing; only Confirm does. If you don't answer, nothing changes, and this request closes on ${terms.closesOn}.`;
}

export function choiceDoneOf(
  ask: PrivacyPageAsk,
  choice: PrivacyPageChoice,
  terms: ChoiceTerms,
): { title: string; body: string } {
  switch (choice) {
    case "declined":
      return {
        title: "You won't hear from us again",
        body: `${terms.firm} has recorded your answer. Nobody there will contact you again, about any role, and your profile won't be shown to any client.`,
      };
    case "none":
      return {
        title: `Your consent will end on ${terms.endsOn}`,
        body: `${terms.firm} has recorded it. Nothing else changes, and you don't need to do anything more.`,
      };
    default:
      return {
        title: ask === "renewal" ? "Thank you, we'll keep your details" : "Thank you, your answer is saved",
        body: `${terms.firm} has recorded it. We've emailed you a copy, with a link to change your mind at any time.`,
      };
  }
}

export function manageAnswerLeadOf(firm: string): string {
  return `What you told ${firm}. You can change it at any time, and it takes effect at once.`;
}

/** Under the answer in force on a manage link: when it was given, and how long it lasts. */
export function inForceLineOf(givenOn: string, until: string | null, role: string | null): string {
  return until
    ? `Given on ${givenOn} · until ${until}`
    : `Given on ${givenOn} · while ${role ? `the ${role} search` : "the search"} is open, and 12 months after`;
}

/** A manage link's change, asked once more. */
export function manageChangeOf(
  ask: PrivacyPageAsk,
  choice: PrivacyPageChoice,
  firm: string,
  roles: string[],
): { title: string; body: string } {
  return choice === "this_role"
    ? {
        title: "Change your answer to this role only?",
        body: `${firm} will consider you for ${theRolesOf(roles)} and may show your profile to its client for it, while the search is open and for 12 months after it closes. It stops keeping your details for other roles.`,
      }
    : {
        title: "Change your answer to No?",
        body: `${firm} will not contact you again, about ${ask === "position" ? "this role or any other" : "any role"}, and won't show your profile to any client. We keep only what we need to remember not to contact you. You can tell us later if you change your mind.`,
      };
}

/** A no is emailed nothing, so only narrowing says a confirmation went. */
export function manageChangedOf(choice: PrivacyPageChoice, firm: string): { title: string; body: string } {
  return choice === "this_role"
    ? { title: "Your answer is now this role only", body: `${firm} has recorded it. We have emailed you a confirmation.` }
    : {
        title: "You won't hear from us again",
        body: `${firm} has recorded your answer, and nobody there will contact you again.`,
      };
}

const TITLES: Record<PrivacyPageConsentPurpose, string> = {
  keep_on_file: "Keep your details on file for future roles",
  mandate: "Consider you for this role",
  share_with_client: "Share your profile with a client",
  marketing: "Career and market updates",
};

/** A purpose's heading on the request page, and its name beside an answer. */
export function consentTitleOf(purpose: PrivacyPageConsentPurpose): string {
  return TITLES[purpose];
}

export function requestTitleOf(firm: string): string {
  return `${firm} asks for your permission`;
}

export function requestLeadOf(firm: string): string {
  return `${firm} holds some of your professional details. We would like your permission for the uses below. Each is a separate choice.`;
}

export const REQUEST_SILENCE =
  "You don't have to answer. If you don't, nothing changes: we keep holding your details only as our privacy notice says.";

export function renewalTitleOf(endsOn: string): string {
  return `Your consent to keep your details ends on ${endsOn}`;
}

export function renewalLeadOf(firm: string, months: number): string {
  return `Would you like ${firm} to keep your details on file for future roles for another ${months} months?`;
}

export function renewalBlockTitleOf(months: number): string {
  return `Keep your details on file for another ${months} months`;
}

export function renewalSilenceOf(endsOn: string): string {
  return `You don't have to answer. If you don't, your consent ends on ${endsOn} and we keep your details only as our privacy notice says.`;
}

export function answeredBodyOf(firm: string, agreedToAnything: boolean): string {
  return agreedToAnything
    ? `${firm} has recorded them. We've emailed you a link to change your mind at any time.`
    : `${firm} has recorded them. We've emailed you a confirmation.`;
}

/** A request with no answer on its link; an expired link is told nothing more, so this never says what was answered. */
export function closedBodyOf(firm: string, closedOn: string): string {
  return `It was open for 30 days and closed on ${closedOn}. Not answering changed nothing: ${firm} holds your details only as its privacy notice says, and it is not consent.`;
}

export function manageLeadOf(firm: string): string {
  return `What you've agreed to with ${firm}. You can withdraw any of them, and it takes effect at once.`;
}

export function withdrawConfirmationOf(purpose: PrivacyPageConsentPurpose): { title: string; body: string } {
  switch (purpose) {
    case "keep_on_file":
      return {
        title: "Withdraw your consent to keep your details on file?",
        body: "We will no longer keep your details for future roles on the strength of your consent. What we hold is then kept only as our privacy notice says. You can agree again later.",
      };
    case "mandate":
      return {
        title: "Withdraw your consent to be considered for this role?",
        body: "We will no longer consider you for this role on the strength of your consent. You can agree again later.",
      };
    case "marketing":
      return {
        title: "Withdraw your consent to career and market updates?",
        body: "We will stop sending you updates. You can agree again later.",
      };
    case "share_with_client":
      return {
        title: "Withdraw your consent to share your profile?",
        body: "We will no longer share your profile with the client on the strength of your consent. You can agree again later.",
      };
  }
}

export function withdrawnBodyOf(firm: string): string {
  return `${firm} has recorded it and will no longer rely on it. We have emailed you a confirmation.`;
}
