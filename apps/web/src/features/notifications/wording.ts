import { defineWording } from "../../lib/wording/wording";

/** The Notifications screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const notificationsWording = defineWording(
  "notifications",
  { page: "Notifications" },
  {
    "notificationPanel.youreAllCaughtUp": {
      kind: "empty-state",
      area: "Notification panel",
      text: "You're all caught up",
    },
    "notificationPanel.nothingHereYet": { kind: "empty-state", area: "Notification panel", text: "Nothing here yet" },
    "notificationPanel.newTasksMentionsAndReplies": {
      kind: "description",
      area: "Notification panel",
      text: "New tasks, mentions and replies show up here.",
    },
    "notificationPanel.tasksMentionsAndRepliesOn": {
      kind: "description",
      area: "Notification panel",
      text: "Tasks, mentions and replies on your positions show up here.",
    },
    "notificationSentence.isOnYourTasks": {
      kind: "description",
      area: "Notification sentence",
      text: "{task} is on your tasks",
    },
    "notificationSentence.debriefIsOnYourTasks": {
      kind: "description",
      area: "Notification sentence",
      text: "Debrief is on your tasks · {due}",
    },
    "notificationSentence.debriefIsOnYourTasks2": {
      kind: "description",
      area: "Notification sentence",
      text: "Debrief is on your tasks",
    },
    "useNotificationActions.snoozedUntilToast": {
      kind: "toast",
      area: "Notification actions",
      text: "Snoozed until {hint}",
    },
    "useNotificationActions.archivedToast": { kind: "toast", area: "Notification actions", text: "Archived" },
  },
);
