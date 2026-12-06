import { defineWording } from "../../lib/wording/wording";

/** The Home screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const homeWording = defineWording(
  "home",
  { page: "Home" },
  {
    "needsAttention.youreSeeingYourActionsAnd": {
      kind: "description",
      area: "Needs attention",
      text: "You're seeing your actions and what waits across the positions you lead",
    },
    "needsAttention.youreSeeingActionsAssignedTo": {
      kind: "description",
      area: "Needs attention",
      text: "You're seeing actions assigned to you",
    },
    "needsAttention.moreWaitOnEachPositions": {
      kind: "description",
      area: "Needs attention",
      text: "More wait on each position's Outreach page.",
    },
    "needsAttention.moreAreOnMyTasks": { kind: "description", area: "Needs attention", text: "More are on My tasks." },
    "needsAttention.connectYourMailboxToSee": {
      kind: "description",
      area: "Needs attention",
      text: "Connect your mailbox to see replies and delivery problems here.",
    },
    "needsAttention.yourMailboxNeedsReconnectingSo": {
      kind: "description",
      area: "Needs attention",
      text: "Your mailbox needs reconnecting, so new replies may be missing.",
    },
    "needsAttention.reloadThePageYourTasks": {
      kind: "error",
      area: "Needs attention",
      text: "Reload the page. Your tasks and outreach are still on each position.",
    },
    "needsAttention.repliesAndTasksOnThe": {
      kind: "empty-state",
      area: "Needs attention",
      text: "Replies and tasks on the positions you lead land here.",
    },
    "needsAttention.nothingIsDueTodayOneTask": {
      kind: "empty-state",
      area: "Needs attention",
      text: "Nothing is due today. 1 task is coming up on My tasks.",
    },
    "needsAttention.nothingIsDueTodayTasks": {
      kind: "empty-state",
      area: "Needs attention",
      text: "Nothing is due today. {comingUp} tasks are coming up on My tasks.",
    },
    "needsAttention.repliesFollowUpsAndTasks": {
      kind: "description",
      area: "Needs attention",
      text: "Replies, follow-ups and tasks land here as they come in.",
    },
    "needsAttention.onceYoureOnAPosition": {
      kind: "empty-state",
      area: "Needs attention",
      text: "Once you're on a position, replies from executives, follow-ups and your tasks gather here, most urgent first.",
    },
    "positionsTable.showingPositionsYouAreOn": {
      kind: "description",
      area: "Positions table",
      text: "Showing positions you are on",
    },
    "positionsTable.whenALeadAddsYou": {
      kind: "description",
      area: "Positions table",
      text: "When a lead adds you to a position, it appears here with its stage, health and next milestone. You can also open one yourself.",
    },
    "todayPanel.reloadThePageYourCalendar": {
      kind: "description",
      area: "Today panel",
      text: "Reload the page. Your calendar and the calls you set are still on each executive.",
    },
    "todayPanel.reloadThePageTheCalls": {
      kind: "description",
      area: "Today panel",
      text: "Reload the page. The calls you set for today are still on My tasks.",
    },
    "todayPanel.connectYourMailboxAndTodays": {
      kind: "empty-state",
      area: "Today panel",
      text: "Connect your mailbox and today's meetings with executives show here, with a link to read up before each one.",
    },
    "todayPanel.couldntReadYourCalendarJust": {
      kind: "description",
      area: "Today panel",
      text: "Couldn't read your calendar just now. Calls you set on an executive still show here.",
    },
    "todayPanel.noMeetingsWithExecutivesOr": {
      kind: "description",
      area: "Today panel",
      text: "No meetings with executives or calls set for today.",
    },
    "todayPanel.couldntReadYourCalendarCalls": {
      kind: "description",
      area: "Today panel",
      text: "Couldn't read your calendar. Calls you set still show.",
    },
    "todayPanel.couldntReadTheCallsYou": {
      kind: "description",
      area: "Today panel",
      text: "Couldn't read the calls you set. Your calendar still shows.",
    },
    "todayPanel.thatsEverythingForToday": {
      kind: "description",
      area: "Today panel",
      text: "That's everything for today.",
    },
    "todayPanel.beforeYourNextCall": { kind: "description", area: "Today panel", text: "Before your next call" },
    "todayPanel.reviewTheirProfileAndNotes": {
      kind: "description",
      area: "Today panel",
      text: "Review {firstName}'s profile and notes.",
    },
    "todayPanel.reviewThemProfileAndNotes": {
      kind: "description",
      area: "Today panel",
      text: "Review them's profile and notes.",
    },
    "homePage.youMayNoLongerHave": {
      kind: "empty-state",
      area: "Home page",
      text: "You may no longer have access, or the request failed. Reload the page, and ask an admin if it keeps happening.",
    },
    "homePage.nothingNeedsYourAttention": {
      kind: "description",
      area: "Home page",
      text: "Nothing needs your attention",
    },
    "homePage.nothingOnTodaysCalendar": { kind: "description", area: "Home page", text: "Nothing on today's calendar" },
    "homePage.positionSharedWithYouBy": {
      kind: "description",
      area: "Home page",
      text: "1 position shared with you by {sharer}",
    },
    "homePage.positionSharedWithYouByYourSearchFirm": {
      kind: "description",
      area: "Home page",
      text: "1 position shared with you by your search firm",
    },
    "homePage.positionsSharedWithYouBy": {
      kind: "description",
      area: "Home page",
      text: "{liveCount} positions shared with you by {sharer}",
    },
    "homePage.positionsSharedWithYouByYourSearchFirm": {
      kind: "description",
      area: "Home page",
      text: "{liveCount} positions shared with you by your search firm",
    },
    "homePage.noPositionsSharedWithYou": {
      kind: "empty-state",
      area: "Home page",
      text: "No positions shared with you yet",
    },
    "homePage.whenSharesAPositionWith": {
      kind: "empty-state",
      area: "Home page",
      text: "When {sharer} shares a position with you, it'll appear here.",
    },
    "homePage.whenSharesAPositionWithYourSearchFirm": {
      kind: "empty-state",
      area: "Home page",
      text: "When your search firm shares a position with you, it'll appear here.",
    },
    "homePage.dropInTheBriefAnd": {
      kind: "description",
      area: "Home page",
      text: "Drop in the brief, and Uncava fills in the position for you to check.",
    },
    "homePage.repliesAndFollowUpsReach": {
      kind: "description",
      area: "Home page",
      text: "Replies and follow-ups reach Home once Uncava can see your outreach.",
    },
    "homePage.leadsAndResearchersEachGet": {
      kind: "description",
      area: "Home page",
      text: "Leads and researchers each get their own Home.",
    },
    "homePage.eachPositionBelongsToOne": {
      kind: "description",
      area: "Home page",
      text: "Each position belongs to one {unitLower}.",
    },
    "homePage.aNewWorkspaceReadyTo": {
      kind: "description",
      area: "Home page",
      text: "A new workspace, ready to set up",
    },
    "homePage.onceAPositionIsOpen": {
      kind: "description",
      area: "Home page",
      text: "Once a position is open, this page fills with replies and what needs you each day.",
    },
    "needsAttention.couldntLoadWhatNeedsYouTitle": {
      kind: "error",
      area: "Needs attention",
      text: "Couldn't load what needs you",
    },
    "needsAttention.nothingWaitsOnYourTeamTitle": {
      kind: "empty-state",
      area: "Needs attention",
      text: "Nothing waits on your team",
    },
    "needsAttention.youreAllCaughtUpTitle": {
      kind: "empty-state",
      area: "Needs attention",
      text: "You're all caught up",
    },
    "needsAttention.nothingNeedsYouYetTitle": {
      kind: "empty-state",
      area: "Needs attention",
      text: "Nothing needs you yet",
    },
    "positionsTable.youreNotOnAnyPositionTitle": {
      kind: "empty-state",
      area: "Positions table",
      text: "You're not on any position yet",
    },
    "todayPanel.couldntLoadTodayTitle": { kind: "error", area: "Today panel", text: "Couldn't load today" },
    "todayPanel.noCalendarConnectedTitle": { kind: "empty-state", area: "Today panel", text: "No calendar connected" },
    "todayPanel.aClearDayTitle": { kind: "empty-state", area: "Today panel", text: "A clear day" },
    "homePage.couldntLoadHomeTitle": { kind: "error", area: "Home page", text: "Couldn't load Home" },
  },
);
