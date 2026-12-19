import { defineWording } from "../../lib/wording/wording";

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
      kind: "error",
      area: "Extension connect page",
      text: "Too many attempts to connect the extension. Try again in an hour.",
    },
    "extensionConnectPage.theWorkspaceCouldNotCreate": {
      kind: "error",
      area: "Extension connect page",
      text: "The workspace could not create a session for the extension.",
    },
    "extensionConnectPage.couldNotReachTheExtension": {
      kind: "description",
      area: "Extension connect page",
      text: "This page could not reach Uncava Capture. Add it from the Chrome Web Store, then come back and try again. If it is already installed, check it is turned on at chrome://extensions.",
    },
    "captureExtensionCard.installTitle": {
      kind: "banner",
      area: "Home: get the extension",
      text: "Save executives from LinkedIn in one click",
    },
    "captureExtensionCard.installBody": {
      kind: "banner",
      area: "Home: get the extension",
      text: "UNCAVA Capture adds a side panel to Chrome: on a LinkedIn profile or company page, file the person or company into a position without leaving the page.",
    },
    "captureExtensionCard.connectBody": {
      kind: "banner",
      area: "Home: get the extension",
      text: "The extension is installed. Connect it to this workspace once, and it is ready on every LinkedIn profile and company page.",
    },
    "captureExtensionHint.pipelineEmpty": {
      kind: "empty-state",
      area: "Pipeline view",
      text: "Reading profiles on LinkedIn? Save them here in one click with UNCAVA Capture.",
    },
  },
);
