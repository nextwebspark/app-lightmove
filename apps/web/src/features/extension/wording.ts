import { defineWording } from "../../lib/wording/wording";

/** The Browser extension screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const extensionWording = defineWording(
  "extension",
  { page: "Browser extension" },
  {
    "extensionConnectPage.youCanCloseThisTab": {
      kind: "description",
      area: "Extension connect page",
      text: "You can close this tab. Open the extension from your toolbar, or press ⌥⇧L, on any company page to capture it into a mandate.",
    },
    "extensionConnectPage.handingTheSessionToThe": {
      kind: "description",
      area: "Extension connect page",
      text: "Handing the session to the extension.",
    },
    "extensionConnectPage.tooManyAttemptsToConnect": {
      kind: "description",
      area: "Extension connect page",
      text: "Too many attempts to connect the extension. Try again in an hour.",
    },
    "extensionConnectPage.theWorkspaceCouldNotCreate": {
      kind: "description",
      area: "Extension connect page",
      text: "The workspace could not create a session for the extension.",
    },
  },
);
