import { defineWording } from "../../lib/wording/wording";

/** The Connect an app screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const connectAppWording = defineWording(
  "connectApp",
  { page: "Connect an app" },
  {
    "consentOutcomes.itCanNowReadIn": {
      kind: "description",
      area: "Consent outcomes",
      text: "It can now read {grantedSummary} in {workspaceName}. You can close this window.",
    },
    "consentOutcomes.itAppearsInSettingsConnected": {
      kind: "description",
      area: "Consent outcomes",
      text: "It appears in Settings → Connected AI apps, where you can disconnect it at any time.",
    },
    "consentOutcomes.wasToldNoAndCan": {
      kind: "description",
      area: "Consent outcomes",
      text: "{clientName} was told no and can read nothing. You can close this window.",
    },
    "consentOutcomes.uncavaCouldntConnectAndIt": {
      kind: "description",
      area: "Consent outcomes",
      text: "Uncava couldn't connect {clientName}, and it can read nothing. Start the connection again from the app.",
    },
    "consentOutcomes.youreSignedInAsA": {
      kind: "description",
      area: "Consent outcomes",
      text: "You're signed in as a client contact of {workspaceName}, so {clientName} can't connect on your behalf. The positions shared with you stay open in Uncava as usual.",
    },
    "consentOutcomes.anAiAppCanConnect": {
      kind: "description",
      area: "Consent outcomes",
      text: "An AI app can connect only once your email address is verified. Follow the link we sent you, then start the connection again from the app.",
    },
    "consentOutcomes.nothingWasSharedAndYou": {
      kind: "description",
      area: "Consent outcomes",
      text: "Nothing was shared, and you were not sent anywhere. Start the connection again from the app.",
    },
    "workspacePicker.oneWorkspacePerConnectionConnect": {
      kind: "description",
      area: "Workspace picker",
      text: "One workspace per connection. Connect again to add another.",
    },
    "consentRequest.theAppIsntOneUncava": {
      kind: "description",
      area: "Consent request",
      text: "The app isn't one Uncava knows, or asked to send you back to an address it never registered.",
    },
    "consentRequest.thisRequestHasExpiredOr": {
      kind: "description",
      area: "Consent request",
      text: "This request has expired or was already answered.",
    },
    "consentRequest.theAppAskedForAccess": {
      kind: "description",
      area: "Consent request",
      text: "The app asked for access Uncava doesn't offer.",
    },
    "consentRequest.uncavaCouldntCompleteTheConnection": {
      kind: "description",
      area: "Consent request",
      text: "Uncava couldn't complete the connection. Try again in a moment.",
    },
    "consentRequest.theAppsRequestWasIncomplete": {
      kind: "description",
      area: "Consent request",
      text: "The app's request was incomplete or not one Uncava accepts.",
    },
    "oAuthConsentPage.whatItCanRead": { kind: "description", area: "O auth consent page", text: "What it can read" },
    "oAuthConsentPage.readOnlyItCantAdd": {
      kind: "description",
      area: "O auth consent page",
      text: "Read-only: it can't add, change or delete anything. It reaches only the positions you can open today, and loses them when you do. Disconnect it any time in Settings → Connected AI apps.",
    },
    "oAuthConsentPage.eitherWayYouGoBack": {
      kind: "description",
      area: "O auth consent page",
      text: "Either way you go back to {redirectHost}.",
    },
  },
);
