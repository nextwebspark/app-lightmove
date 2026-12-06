import { defineWording } from "../../lib/wording/wording";

/** The Webhooks screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const webhooksWording = defineWording(
  "webhooks",
  { page: "Webhooks" },
  {
    "addWebhookDialog.whatItHearsAbout": { kind: "dialog", area: "Add webhook dialog", text: "What it hears about" },
    "addWebhookDialog.itHearsAboutEveryPosition": {
      kind: "dialog",
      area: "Add webhook dialog",
      text: "It hears about every position in {workspaceName}, including the ones you are not on. Uncava retries a failed delivery for a day, then gives up on it.",
    },
    "webhookDeliveriesDialog.sentAgainItAppearsHereToast": {
      kind: "toast",
      area: "Webhook deliveries dialog",
      text: "Sent again. It appears here within a minute.",
    },
    "webhookDeliveriesDialog.theLastDays": {
      kind: "description",
      area: "Webhook deliveries dialog",
      text: "{url} · the last 30 days",
    },
    "webhookDeliveriesDialog.nothingSentInTheLast": {
      kind: "dialog",
      area: "Webhook deliveries dialog",
      text: "Nothing sent in the last 30 days.",
    },
    "webhookSecretDialog.secretCopiedToast": { kind: "toast", area: "Webhook secret dialog", text: "Secret copied" },
    "webhookSecretDialog.couldntCopySelectItAndToast": {
      kind: "toast",
      area: "Webhook secret dialog",
      text: "Couldn't copy — select it and copy it yourself",
    },
    "webhookSecretDialog.uncavaSignsEveryMessageTo": {
      kind: "dialog",
      area: "Webhook secret dialog",
      text: "Uncava signs every message to {url} with this secret. Paste it where the endpoint checks signatures.",
    },
    "webhooks.retryingLastAnswer": { kind: "description", area: "Webhooks", text: "Retrying · last answer {answer}" },
    "webhooks.sending": { kind: "description", area: "Webhooks", text: "Sending" },
    "settingsWebhooksPage.testEventSentItAppearsToast": {
      kind: "toast",
      area: "Settings webhooks page",
      text: "Test event sent. It appears under Deliveries within a minute.",
    },
    "settingsWebhooksPage.tellYourAtsHrisOr": {
      kind: "description",
      area: "Settings webhooks page",
      text: "Tell your ATS, HRIS or automation tool when something happens on a position: an executive's status changes, a company moves stage, a position opens. Uncava posts a signed JSON message to each address you add here.",
    },
    "settingsWebhooksPage.wasSwitchedOff": {
      kind: "description",
      area: "Settings webhooks page",
      text: "{url} was switched off.",
    },
    "settingsWebhooksPage.itsLastDeliveriesFailedSo": {
      kind: "description",
      area: "Settings webhooks page",
      text: "Its last {consecutiveFailures} deliveries failed, so Uncava stopped sending to it. Fix the address, then turn it back on.",
    },
    "settingsWebhooksPage.uncavaSendsItNothingUntil": {
      kind: "description",
      area: "Settings webhooks page",
      text: "Uncava sends it nothing until it is turned back on.",
    },
    "settingsWebhooksPage.addAnHttpsAddressAnd": {
      kind: "description",
      area: "Settings webhooks page",
      text: "Add an HTTPS address and choose what it hears about. Uncava tells it within a minute of each change, made on screen, through a key or by an AI app.",
    },
    "settingsWebhooksPage.uncavaStopsTellingAnythingAnd": {
      kind: "dialog",
      area: "Settings webhooks page",
      text: "Uncava stops telling {url} anything, and drops the deliveries still waiting to be retried.",
    },
  },
);
