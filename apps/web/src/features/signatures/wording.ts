import { defineWording } from "../../lib/wording/wording";

/** The Email signatures screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const signaturesWording = defineWording(
  "signatures",
  { page: "Email signatures" },
  {
    "layoutSketch.writeItYourOwnWay": { kind: "description", area: "Layout sketch", text: "Write it your own way" },
    "signatureChooser.yourSignaturesCouldNotBe": {
      kind: "description",
      area: "Signature chooser",
      text: "Your signatures could not be read, so this email goes without one.",
    },
    "signatureEditor.signatureSavedToast": { kind: "toast", area: "Signature editor", text: "Signature saved" },
    "signatureEditor.testSentToToast": { kind: "toast", area: "Signature editor", text: "Test sent to {sentTo}" },
    "signatureEditor.aSignatureHoldsUpToToast": {
      kind: "toast",
      area: "Signature editor",
      text: "A signature holds up to {maxPictures} pictures",
    },
    "signatureEditor.keepItToCharacters": {
      kind: "description",
      area: "Signature editor",
      text: "Keep it to {customBodyMaxLength} characters",
    },
    "signatureEditor.thatWouldHoldMoreThanToast": {
      kind: "toast",
      area: "Signature editor",
      text: "That would hold more than {maxPictures} pictures. Remove one from Anything else first.",
    },
    "signatureEditor.typeAnythingAndInsertPictures": {
      kind: "description",
      area: "Signature editor",
      text: "Type anything and insert pictures — your group's logo, a membership badge — and pick each one's size. These are your own words: a later change to your profile won't update them.",
    },
    "signatureEditor.aSecondNumberOptional": {
      kind: "description",
      area: "Signature editor",
      text: "A second number · optional",
    },
    "signatureEditor.onlyOnThisSignatureOptional": {
      kind: "description",
      area: "Signature editor",
      text: "Only on this signature · optional",
    },
    "signatureEditor.anythingElseOptional": {
      kind: "description",
      area: "Signature editor",
      text: "Anything else · optional",
    },
    "signatureEditor.turnThisIntoACustom": {
      kind: "description",
      area: "Signature editor",
      text: "Turn this into a Custom signature you can edit freely? Your details become words you edit, and stop following your profile.",
    },
    "signatureEditor.yourProfilePhotoChangeIt": {
      kind: "help",
      area: "Signature editor",
      text: "Your profile photo. Change it in Profile.",
    },
    "signatureEditor.uploadAPhotoInProfile": {
      kind: "help",
      area: "Signature editor",
      text: "Upload a photo in Profile to show it here.",
    },
    "signatureEditor.sLogoFromYourWorkspace": {
      kind: "help",
      area: "Signature editor",
      text: "{company}'s logo, from your workspace",
    },
    "signatureEditor.yourWorkspaceHasNoLogo": {
      kind: "help",
      area: "Signature editor",
      text: "Your workspace has no logo yet. An admin picks the company in Settings → General.",
    },
    "signatureEditor.yourBookingLinkSoAn": {
      kind: "help",
      area: "Signature editor",
      text: "Your booking link, so an executive can pick a time",
    },
    "signatureEditor.connectYourMailboxOnThe": {
      kind: "help",
      area: "Signature editor",
      text: "Connect your mailbox on the Outreach page to get a booking link.",
    },
    "signatureEditor.thisIsYourDefaultMake": {
      kind: "help",
      area: "Signature editor",
      text: "This is your default. Make another one the default to change it.",
    },
    "signatureEditor.tickedOnEveryNewEmail": {
      kind: "help",
      area: "Signature editor",
      text: "Ticked on every new email and reply. You can switch it per email.",
    },
    "signatureEditor.drawnAsGmailAndOutlook": {
      kind: "description",
      area: "Signature editor",
      text: "Drawn as Gmail and Outlook show it. Your photo, logo and pictures are hosted by Uncava, so they show in replies and forwards too.",
    },
    "signatureEditor.onlyOnThisSignature": {
      kind: "description",
      area: "Signature editor",
      text: "Only on this signature",
    },
    "signatureMailboxNote.uncavaAddsYourSignatureTo": {
      kind: "description",
      area: "Signature mailbox note",
      text: "Uncava adds your signature to the emails it sends for you. A mailbox doesn’t add its own to email sent through an app.",
    },
    "signatureMailboxNote.connectYourMailboxToSend": {
      kind: "description",
      area: "Signature mailbox note",
      text: "Connect your mailbox to send with a signature",
    },
    "signatureMailboxNote.uncavaSendsFromYourOwn": {
      kind: "description",
      area: "Signature mailbox note",
      text: "Uncava sends from your own address and adds the signature itself.",
    },
    "signatureMailboxNote.stoppedLettingUncavaSendFrom": {
      kind: "description",
      area: "Signature mailbox note",
      text: "{host} stopped letting Uncava send from it, so nothing goes until you reconnect.",
    },
    "signatureMailboxNote.uncavaAddsTheSignatureBelow": {
      kind: "description",
      area: "Signature mailbox note",
      text: "Uncava adds the signature below. {host}’s own signature isn’t added to email sent through an app.",
    },
    "settingsSignaturesPage.pickALayoutUncavaFills": {
      kind: "description",
      area: "Settings signatures page",
      text: "Pick a layout. Uncava fills it in from your profile and your workspace, and you can change anything after.",
    },
    "settingsSignaturesPage.whatYouDontChangeFollows": {
      kind: "description",
      area: "Settings signatures page",
      text: "What you don't change follows your profile and workspace, so an edit there reaches every signature.",
    },
    "settingsSignaturesPage.whatClosesEveryEmailYou": {
      kind: "description",
      area: "Settings signatures page",
      text: "What closes every email you send from Uncava",
    },
    "settingsSignaturesPage.defaultSignatureChangedToast": {
      kind: "toast",
      area: "Settings signatures page",
      text: "Default signature changed",
    },
    "settingsSignaturesPage.signatureDuplicatedToast": {
      kind: "toast",
      area: "Settings signatures page",
      text: "Signature duplicated",
    },
    "settingsSignaturesPage.deletedToast": { kind: "toast", area: "Settings signatures page", text: "{name} deleted" },
    "settingsSignaturesPage.yourEmailsGoWithoutOne": {
      kind: "empty-state",
      area: "Settings signatures page",
      text: "Your emails go without one. Pick a layout and Uncava fills it in from your profile.",
    },
    "settingsSignaturesPage.youKeepSignaturesTheMost": {
      kind: "description",
      area: "Settings signatures page",
      text: "You keep {limit} signatures, the most there can be. Delete one to make another.",
    },
  },
);
