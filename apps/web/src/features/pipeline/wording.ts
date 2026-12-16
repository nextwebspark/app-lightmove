import { defineWording } from "../../lib/wording/wording";

export const pipelineWording = defineWording(
  "pipeline",
  { page: "Pipeline" },
  {
    "clientVisibleSwitch.visibleToTheWithoutConsentToast": {
      kind: "toast",
      area: "Client visible switch",
      text: "Visible to the {unitLower}, without consent on record. The audit log notes it",
    },
    "consentPromptDialog.wasAskedByEmailOnAnd": {
      kind: "dialog",
      area: "Consent prompt dialog",
      text: "{fullName} was asked by email on {askedOn} and hasn't answered.",
    },
    "consentPromptDialog.wasAskedByEmailAnd": {
      kind: "dialog",
      area: "Consent prompt dialog",
      text: "{fullName} was asked by email and hasn't answered.",
    },
    "consentPromptDialog.hasntAgreedToBePut": {
      kind: "dialog",
      area: "Consent prompt dialog",
      text: "{fullName} hasn't agreed to be put forward for this position.",
    },
    "consentPromptDialog.youTrackConsentSoTheir": {
      kind: "dialog",
      area: "Consent prompt dialog",
      text: "You track consent, so their yes should come before the {unitLower} sees their profile. Record consent saves their answer and its proof; Show anyway shows them now, and the audit log notes it.",
    },
    "pipelineBoard.changedOnTheBoardWhileToast": {
      kind: "toast",
      area: "Pipeline board",
      text: "{fullName} changed on the board while you chose why. Nothing was saved; check their card.",
    },
    "pipelineBoard.dropAnExecutiveHere": {
      kind: "description",
      area: "Pipeline board",
      text: "Drop an executive here",
    },
    "pipelineBoard.noDefaultStatusToGive": {
      kind: "description",
      area: "Pipeline board",
      text: "No default status to give",
    },
    "pipelineView.noExecutivesMatchThatSearch": {
      kind: "empty-state",
      area: "Pipeline view",
      text: "No executives match that search.",
    },
    "pipelineView.noExecutivesOnThisPosition": {
      kind: "empty-state",
      area: "Pipeline view",
      text: "No executives on this position yet. Add one, or find executives from Table.",
    },
    "pipelineView.visibleToTheWithoutConsentToast": {
      kind: "toast",
      area: "Pipeline view",
      text: "Visible to the {unitLower}, without consent on record. The audit log notes it",
    },
    "scheduleCallLauncher.isMarkedDoNotContact": {
      kind: "description",
      area: "Schedule call launcher",
      text: "{fullName} is marked do not contact.",
    },
    "scheduleCallLauncher.thereIsNoEmailOn": {
      kind: "description",
      area: "Schedule call launcher",
      text: "There is no email on file to send {fullName} the invite.",
    },
    "scheduleCallLauncher.thereIsNoEmailOnFile": {
      kind: "description",
      area: "Schedule call launcher",
      text: "There is no email on file to send {fullName} the invite. Add one to their profile first.",
    },
    "usePipelineWrites.movedToToast": {
      kind: "toast",
      area: "Pipeline writes",
      text: "{fullName} moved to {stageLabel} · {statusLabel}",
    },
  },
);
