import type { PrivacyPageConsentPurpose } from "../api/privacyPageApi";
import { privacyWording } from "../wording";

/** The consent request and manage screens' words (`Privacy.dc.html`, #1267); the firm speaks, Uncava is the software. */

const TITLES: Record<PrivacyPageConsentPurpose, string> = {
  keep_on_file: "Keep your details on file for future roles",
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
  return privacyWording.text("consentPageCopy.holdsSomeOfYourProfessional", { firm });
}

export const REQUEST_SILENCE =
  "You don't have to answer. If you don't, nothing changes: we keep holding your details only as our privacy notice says.";

export function renewalTitleOf(endsOn: string): string {
  return `Your consent to keep your details ends on ${endsOn}`;
}

export function renewalLeadOf(firm: string, months: number): string {
  return privacyWording.text("consentPageCopy.wouldYouLikeToKeep", { firm, months });
}

export function renewalBlockTitleOf(months: number): string {
  return `Keep your details on file for another ${months} months`;
}

export function renewalSilenceOf(endsOn: string): string {
  return privacyWording.text("consentPageCopy.youDontHaveToAnswer", { endsOn });
}

export function answeredBodyOf(firm: string, agreedToAnything: boolean): string {
  return agreedToAnything
    ? privacyWording.text("consentPageCopy.hasRecordedThemWeveEmailed", { firm })
    : privacyWording.text("consentPageCopy.hasRecordedThemWeveEmailedYou", { firm });
}

/** A request with no answer on its link; an expired link is told nothing more, so this never says what was answered. */
export function closedBodyOf(firm: string, closedOn: string): string {
  return privacyWording.text("consentPageCopy.itWasOpenForDays", { closedOn, firm });
}

export function manageLeadOf(firm: string): string {
  return privacyWording.text("consentPageCopy.whatYouveAgreedToWith", { firm });
}

export function withdrawConfirmationOf(purpose: PrivacyPageConsentPurpose): { title: string; body: string } {
  switch (purpose) {
    case "keep_on_file":
      return {
        title: "Withdraw your consent to keep your details on file?",
        body: privacyWording.text("consentPageCopy.weWillNoLongerKeep"),
      };
    case "marketing":
      return {
        title: "Withdraw your consent to career and market updates?",
        body: privacyWording.text("consentPageCopy.weWillStopSendingYou"),
      };
    case "share_with_client":
      return {
        title: "Withdraw your consent to share your profile?",
        body: privacyWording.text("consentPageCopy.weWillNoLongerShare"),
      };
  }
}

export function withdrawnBodyOf(firm: string): string {
  return privacyWording.text("consentPageCopy.hasRecordedItAndWill", { firm });
}
