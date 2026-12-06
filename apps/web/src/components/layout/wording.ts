import { defineWording } from "../../lib/wording/wording";

/** The App shell screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const appShellWording = defineWording(
  "appShell",
  { page: "App shell" },
  {
    "leaveGuard.yourLastChangeHasntBeen": {
      kind: "dialog",
      area: "Leave guard",
      text: "Your last change hasn't been saved. If you leave now, it will be lost.",
    },
    "projectLayout.itMayHaveBeenDeleted": {
      kind: "description",
      area: "Project layout",
      text: "It may have been deleted, or you may not be on its team. Ask the mandate's lead if you think you should have access.",
    },
    "projectLayout.archivedToast": { kind: "toast", area: "Project layout", text: "{positionTitle} archived" },
    "positionQuickActions.fromTheMarketOrTyped": {
      kind: "help",
      area: "Position quick actions",
      text: "From the market, or typed in",
    },
    "positionQuickActions.mapSomeoneToThisPosition": {
      kind: "help",
      area: "Position quick actions",
      text: "Map someone to this position",
    },
    "positionQuickActions.afterACallAMeeting": {
      kind: "help",
      area: "Position quick actions",
      text: "After a call, a meeting, an email",
    },
    "positionQuickActions.pickATimeOnYour": {
      kind: "help",
      area: "Position quick actions",
      text: "Pick a time on your calendar",
    },
    "positionQuickActions.moveSomeoneAlongThePipeline": {
      kind: "help",
      area: "Position quick actions",
      text: "Move someone along the pipeline",
    },
    "positionQuickActions.weCouldntLoadThisPositions": {
      kind: "description",
      area: "Position quick actions",
      text: "We couldn't load this position's executives.",
    },
    "positionQuickActions.nobodyMatchesThatSearch": {
      kind: "description",
      area: "Position quick actions",
      text: "Nobody matches that search.",
    },
    "positionQuickActions.nobodyIsMappedToThis": {
      kind: "description",
      area: "Position quick actions",
      text: "Nobody is mapped to this position yet.",
    },
    "positionQuickActions.keepTypingToNarrowMore": {
      kind: "description",
      area: "Position quick actions",
      text: "Keep typing to narrow — {unlisted} more",
    },
  },
);
