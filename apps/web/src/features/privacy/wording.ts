import { defineWording } from "../../lib/wording/wording";

/** The Privacy screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const privacyWording = defineWording(
  "privacy",
  { page: "Privacy" },
  {
    "consentAnswers.notRenewedEndsOn": {
      kind: "description",
      area: "Consent answers",
      text: "Not renewed, ends on {day}",
    },
    "consentAnswers.no": { kind: "description", area: "Consent answers", text: "No" },
    "consentAnswers.thisLinkHasExpiredWrite": {
      kind: "error",
      area: "Consent answers",
      text: "This link has expired. Write to {contact} instead.",
    },
    "consentAnswers.thisLinkHasExpiredWriteToUs": {
      kind: "error",
      area: "Consent answers",
      text: "This link has expired. Write to us instead.",
    },
    "consentAnswers.nothingYouAgreedToIs": {
      kind: "description",
      area: "Consent answers",
      text: "Nothing you agreed to is in force.",
    },
    "consentPageCopy.holdsSomeOfYourProfessional": {
      kind: "description",
      area: "Consent page copy",
      text: "{firm} holds some of your professional details. We would like your permission for the uses below. Each is a separate choice.",
    },
    "consentPageCopy.wouldYouLikeToKeep": {
      kind: "description",
      area: "Consent page copy",
      text: "Would you like {firm} to keep your details on file for future roles for another {months} months?",
    },
    "consentPageCopy.youDontHaveToAnswer": {
      kind: "description",
      area: "Consent page copy",
      text: "You don't have to answer. If you don't, your consent ends on {endsOn} and we keep your details only as our privacy notice says.",
    },
    "consentPageCopy.hasRecordedThemWeveEmailed": {
      kind: "description",
      area: "Consent page copy",
      text: "{firm} has recorded them. We've emailed you a link to change your mind at any time.",
    },
    "consentPageCopy.hasRecordedThemWeveEmailedYou": {
      kind: "description",
      area: "Consent page copy",
      text: "{firm} has recorded them. We've emailed you a confirmation.",
    },
    "consentPageCopy.itWasOpenForDays": {
      kind: "description",
      area: "Consent page copy",
      text: "It was open for 30 days and closed on {closedOn}. Anything you didn't answer changed nothing, and {firm} holds your details only as its privacy notice says.",
    },
    "consentPageCopy.whatYouveAgreedToWith": {
      kind: "description",
      area: "Consent page copy",
      text: "What you've agreed to with {firm}. You can withdraw any of them, and it takes effect at once.",
    },
    "consentPageCopy.weWillNoLongerKeep": {
      kind: "description",
      area: "Consent page copy",
      text: "We will no longer keep your details for future roles on the strength of your consent. What we hold is then kept only as our privacy notice says. You can agree again later.",
    },
    "consentPageCopy.weWillStopSendingYou": {
      kind: "description",
      area: "Consent page copy",
      text: "We will stop sending you updates. You can agree again later.",
    },
    "consentPageCopy.weWillNoLongerShare": {
      kind: "description",
      area: "Consent page copy",
      text: "We will no longer share your profile with the client on the strength of your consent. You can agree again later.",
    },
    "consentPageCopy.hasRecordedItAndWill": {
      kind: "description",
      area: "Consent page copy",
      text: "{firm} has recorded it and will no longer rely on it. We have emailed you a confirmation.",
    },
    "privacyPageCopy.ourOwnResearch": { kind: "description", area: "Privacy page copy", text: "Our own research." },
    "privacyPageCopy.yourConsentYouCanWithdraw": {
      kind: "description",
      area: "Privacy page copy",
      text: "Your consent. You can withdraw it at any time.",
    },
    "privacyPageCopy.aContractWithYou": {
      kind: "description",
      area: "Privacy page copy",
      text: "A contract with you.",
    },
    "privacyPageCopy.ourLegitimateInterestInFinding": {
      kind: "description",
      area: "Privacy page copy",
      text: "Our legitimate interest in finding candidates for senior roles. We do not sell your details.",
    },
    "privacyPageCopy.youWontReceiveAnyMore": {
      kind: "description",
      area: "Privacy page copy",
      text: "You won't receive any more emails from our consultants, and we won't add your details again.",
    },
    "privacyPageCopy.seeAllYourChoices": {
      kind: "description",
      area: "Privacy page copy",
      text: "See all your choices",
    },
    "privacyPageCopy.willNotContactYouAgain": {
      kind: "description",
      area: "Privacy page copy",
      text: "{firm} will not contact you again, by email or any other way, and will not add your details again. We keep only what we need to remember not to contact you.",
    },
    "privacyPageCopy.dontContactMeAgain": {
      kind: "description",
      area: "Privacy page copy",
      text: "Don't contact me again",
    },
    "privacyPageCopy.weWillSendACopy": {
      kind: "description",
      area: "Privacy page copy",
      text: "We will send a copy of everything we hold about you to the email address we have for you, within one month.",
    },
    "privacyPageCopy.weWillDeleteWhatWe": {
      kind: "description",
      area: "Privacy page copy",
      text: "We will delete what we hold about you within one month, unless the law requires us to keep part of it, and we will tell you when it is done. We keep only a note that you asked, so we do not add your details again.",
    },
    "privacyPageCopy.recordedThatYouWantNo": {
      kind: "description",
      area: "Privacy page copy",
      text: "{firmHas} recorded that you want no more emails. Nobody here will contact you, and your details will not be added again.",
    },
    "privacyPageCopy.recordedYourObjectionNobodyHere": {
      kind: "description",
      area: "Privacy page copy",
      text: "{firmHas} recorded your objection. Nobody here will contact you, and your details will not be added again.",
    },
    "privacyPageCopy.hasYourRequestForA": {
      kind: "description",
      area: "Privacy page copy",
      text: "{privacyTeam} has your request for a copy of your data, and will reply within one month.",
    },
    "privacyPageCopy.hasYourRequestToDelete": {
      kind: "description",
      area: "Privacy page copy",
      text: "{privacyTeam} has your request to delete your data, and will reply within one month.",
    },
    "privacyLinkPage.isResponsibleForYourData": {
      kind: "description",
      area: "Privacy link page",
      text: "{firm} is responsible for your data. This page is provided by Uncava, the software they use.",
    },
    "privacyLinkPage.thisLinkHasExpiredWrite": {
      kind: "error",
      area: "Privacy link page",
      text: "This link has expired. Write to {privacyContactEmail} instead.",
    },
    "privacyLinkPage.thisLinkHasExpiredWriteToUs": {
      kind: "error",
      area: "Privacy link page",
      text: "This link has expired. Write to us instead.",
    },
    "privacyLinkPage.holdsSomeOfYourProfessional": {
      kind: "description",
      area: "Privacy link page",
      text: "{firm} holds some of your professional details so we can consider you for senior roles our clients ask us to fill. This page says what we hold, where it came from, and what you can do about it.",
    },
    "privacyLinkPage.checkThatYouCopiedThe": {
      kind: "description",
      area: "Privacy link page",
      text: "Check that you copied the whole link from the email. If it still doesn't open, reply to the email it came in.",
    },
  },
);
