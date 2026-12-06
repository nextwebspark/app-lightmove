import type { PrivacyCategory, PrivacyPage } from "../api/privacyPageApi";
import { privacyWording } from "../wording";

/** The public privacy page's words (`Privacy.dc.html`): the firm speaks as controller, Uncava only as the software. */

/** The link to Uncava's own notice to executives (#1490), as every candidate email and the privacy page name it. */
export const UNCAVA_NOTICE_LABEL = "How Uncava handles your details";

const CATEGORIES: Record<PrivacyCategory, string> = {
  name_and_role: "Name and current role",
  career: "Career history",
  location: "Where you're based",
  work_email: "Work email address",
  personal_email: "Personal email address",
  phone: "Phone number",
  linkedin: "LinkedIn profile",
  compensation: "Pay and notice period",
  background: "Background, such as nationality",
  notes: "Our consultants' notes",
  documents: "Documents, such as a CV",
  assessments: "Our assessments against a role",
};

export function categoryLabel(category: PrivacyCategory): string {
  return CATEGORIES[category] ?? category;
}

const SOURCES: Record<string, string> = {
  manual: "Our own research.",
  csv: "A list our team put together from its own research.",
  extension: "Your public professional profile.",
  ai_sourced: "A search of public professional profiles.",
  people_search: "A search of public professional profiles.",
};

export function sourceSentence(source: string | null): string {
  return (source && SOURCES[source]) || privacyWording.text("privacyPageCopy.ourOwnResearch");
}

export function basisSentence(basis: PrivacyPage["lawfulBasis"]): string {
  switch (basis) {
    case "consent":
      return privacyWording.text("privacyPageCopy.yourConsentYouCanWithdraw");
    case "contract":
      return privacyWording.text("privacyPageCopy.aContractWithYou");
    default:
      return privacyWording.text("privacyPageCopy.ourLegitimateInterestInFinding");
  }
}

/** `optOut` is offered only by an outreach email's stop link (`?action=opt-out`), never in the list. */
export type PrivacyChoice = "object" | "copy" | "deletion" | "optOut";

export const CHOICES: readonly { key: PrivacyChoice; label: string; detail: string }[] = [
  { key: "object", label: "Don't contact me again", detail: "We stop all contact and will not add your details again." },
  {
    key: "copy",
    label: "Send me a copy of my data",
    detail: "Our privacy team sends you everything we hold, within one month.",
  },
  { key: "deletion", label: "Delete my data", detail: "Our privacy team deletes what we hold, within one month." },
];

/** `controllerName` is null until the firm has named itself; the page then speaks as "we". */
export function confirmationOf(
  choice: PrivacyChoice,
  controllerName: string | null,
): { title: string; body: string; cta: string; back: string } {
  const firm = controllerName ?? "We";
  switch (choice) {
    case "optOut":
      return {
        title: `Stop emails from ${controllerName ?? "us"}?`,
        body: privacyWording.text("privacyPageCopy.youWontReceiveAnyMore"),
        cta: "Stop emails",
        back: privacyWording.text("privacyPageCopy.seeAllYourChoices"),
      };
    case "object":
      return {
        title: "Stop all contact from us?",
        body: privacyWording.text("privacyPageCopy.willNotContactYouAgain", { firm }),
        cta: privacyWording.text("privacyPageCopy.dontContactMeAgain"),
        back: "Back",
      };
    case "copy":
      return {
        title: "Ask for a copy of your data?",
        body: privacyWording.text("privacyPageCopy.weWillSendACopy"),
        cta: "Send the request",
        back: "Back",
      };
    case "deletion":
      return {
        title: "Ask us to delete your data?",
        body: privacyWording.text("privacyPageCopy.weWillDeleteWhatWe"),
        cta: "Send the request",
        back: "Back",
      };
  }
}

export function doneOf(choice: PrivacyChoice, controllerName: string | null): { title: string; body: string } {
  const firmHas = controllerName ? `${controllerName} has` : "We have";
  const privacyTeam = controllerName ? `${controllerName}'s privacy team` : "Our privacy team";
  switch (choice) {
    case "optOut":
      return {
        title: "You won't receive more emails from us",
        body: privacyWording.text("privacyPageCopy.recordedThatYouWantNo", { firmHas }),
      };
    case "object":
      return {
        title: "You won't hear from us again",
        body: privacyWording.text("privacyPageCopy.recordedYourObjectionNobodyHere", { firmHas }),
      };
    case "copy":
      return {
        title: "Your request has been sent",
        body: privacyWording.text("privacyPageCopy.hasYourRequestForA", { privacyTeam }),
      };
    case "deletion":
      return {
        title: "Your request has been sent",
        body: privacyWording.text("privacyPageCopy.hasYourRequestToDelete", { privacyTeam }),
      };
  }
}

export function initialsOf(name: string): string {
  const words = name.trim().split(/\s+/).filter(Boolean);
  return ((words[0]?.[0] ?? "") + (words[1]?.[0] ?? "")).toUpperCase();
}
