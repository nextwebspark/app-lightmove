import { defineWording } from "../../lib/wording/wording";

/** The Tasks screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const tasksWording = defineWording(
  "tasks",
  { page: "Tasks" },
  {
    "myTasksCard.someoneAlreadyDeletedThisTaskToast": {
      kind: "toast",
      area: "My tasks card",
      text: "Someone already deleted this task",
    },
    "nextActionBar.doneSetTheNextOne": {
      kind: "description",
      area: "Next action bar",
      text: "Done. Set the next one?",
    },
    "nextActionBar.noNextActionFor": {
      kind: "description",
      area: "Next action bar",
      text: "No next action for {firstName}",
    },
    "nextActionBar.nothingOpenEveryExecutiveIn": {
      kind: "empty-state",
      area: "Next action bar",
      text: "Nothing open. Every executive in play should have a next action.",
    },
    "nextActionBar.doneToast": { kind: "toast", area: "Next action bar", text: "Done · {title}" },
    "nextActionModal.thisNextActionIsNo": {
      kind: "dialog",
      area: "Next action modal",
      text: "This next action is no longer open.",
    },
    "nextActionModal.assignedToTheyveBeenNotifiedToast": {
      kind: "toast",
      area: "Next action modal",
      text: "Assigned to {fullName} · they've been notified",
    },
    "nextActionModal.nextActionSavedToast": { kind: "toast", area: "Next action modal", text: "Next action saved" },
    "nextActionModal.nextActionSetDueToast": {
      kind: "toast",
      area: "Next action modal",
      text: "Next action set · due {instantDateTime}",
    },
    "nextActionModal.doneTheTimelineHasAToast": {
      kind: "toast",
      area: "Next action modal",
      text: "Done · the timeline has a line for it",
    },
    "nextActionModal.taskDeletedToast": { kind: "toast", area: "Next action modal", text: "Task deleted" },
    "nextActionModal.nextActionReopenedToast": {
      kind: "toast",
      area: "Next action modal",
      text: "Next action reopened",
    },
    "nextActionModal.noPresetMatchesYourText": {
      kind: "dialog",
      area: "Next action modal",
      text: "No preset matches. Your text is saved as written.",
    },
    "nextActionModal.thisPositionsTeamOnly": {
      kind: "dialog",
      area: "Next action modal",
      text: "This position's team only",
    },
    "nextActionModal.thisNextActionIsDone": {
      kind: "dialog",
      area: "Next action modal",
      text: "This next action is done. Reopen it to change it.",
    },
    "nextActionModal.thisNextActionWasDeleted": {
      kind: "dialog",
      area: "Next action modal",
      text: "This next action was deleted.",
    },
    "nextActionModal.onlyWhoeverSetThisWhoever": {
      kind: "dialog",
      area: "Next action modal",
      text: "Only whoever set this, whoever it's assigned to, or the lead can change it. Anyone on the team can mark it done.",
    },
    "myTasksPage.acrossEveryPositionYouWork": {
      kind: "description",
      area: "My tasks page",
      text: "Across every position you work on",
    },
  },
);
