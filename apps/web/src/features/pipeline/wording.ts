import { defineWording } from "../../lib/wording/wording";

/** The Pipeline screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const pipelineWording = defineWording(
  "pipeline",
  { page: "Pipeline" },
  {
    "clientVisibleSwitch.requestSentToToast": {
      kind: "toast",
      area: "Client visible switch",
      text: "Request sent to {split}.",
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
      kind: "description",
      area: "Pipeline view",
      text: "No executives match that search.",
    },
    "pipelineView.noExecutivesOnThisPosition": {
      kind: "empty-state",
      area: "Pipeline view",
      text: "No executives on this position yet. Add one, or find executives from Table.",
    },
    "pipelineView.thisPositionIsArchived": {
      kind: "description",
      area: "Pipeline view",
      text: "This position is archived",
    },
    "pipelineView.outreachEmailIsntSwitchedOn": {
      kind: "description",
      area: "Pipeline view",
      text: "Outreach email isn't switched on for your workspace",
    },
    "pipelineView.yourMailboxCouldntBeRead": {
      kind: "description",
      area: "Pipeline view",
      text: "Your mailbox couldn't be read just now",
    },
    "pipelineView.connectYourMailboxToBook": {
      kind: "description",
      area: "Pipeline view",
      text: "Connect your mailbox to book a call",
    },
    "pipelineView.yourMailboxNeedsReconnectingBefore": {
      kind: "description",
      area: "Pipeline view",
      text: "Your mailbox needs reconnecting before a call can be booked",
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
