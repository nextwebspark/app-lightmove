import { defineWording } from "../../lib/wording/wording";

/** The Positions screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const positionsWording = defineWording(
  "positions",
  { page: "Positions" },
  {
    "addClientContactModal.contactAddedToThisMandateToast": {
      kind: "toast",
      area: "Add client contact modal",
      text: "Contact added to this mandate",
    },
    "addClientContactModal.inviteSomeoneFromToThis": {
      kind: "dialog",
      area: "Add client contact modal",
      text: "Invite someone from {clientName} to this project",
    },
    "addClientContactModal.someoneWhoHasAlreadyAccepted": {
      kind: "dialog",
      area: "Add client contact modal",
      text: "Someone who has already accepted gets this mandate straight away. Anyone still holding an unaccepted invite joins it the moment they accept.",
    },
    "addClientContactModal.inviteSentToToast": {
      kind: "toast",
      area: "Add client contact modal",
      text: "Invite sent to {email}",
    },
    "addClientContactModal.nameAndEmailAreRequired": {
      kind: "error",
      area: "Add client contact modal",
      text: "Name and email are required.",
    },
    "addClientContactModal.enterAValidWorkEmail": {
      kind: "error",
      area: "Add client contact modal",
      text: "Enter a valid work email address.",
    },
    "addClientContactModal.wellEmailAnInviteThey": {
      kind: "description",
      area: "Add client contact modal",
      text: "We'll email an invite. They join the project as a client contact once they accept.",
    },
    "addTeamMemberModal.pickFromTheFirmDirectory": {
      kind: "dialog",
      area: "Add team member modal",
      text: "Pick from the firm directory and set the role they join with",
    },
    "addTeamMemberModal.everyoneInTheDirectoryIs": {
      kind: "dialog",
      area: "Add team member modal",
      text: "Everyone in the directory is already on this project.",
    },
    "newProjectModal.mapDeliveryDateMustBe": {
      kind: "error",
      area: "New project modal",
      text: "Map delivery date must be after the project start date.",
    },
    "newProjectModal.shortlistDeliveryDateMustBe": {
      kind: "error",
      area: "New project modal",
      text: "Shortlist delivery date must be after the project start date.",
    },
    "newProjectModal.positionCreatedYoureItsLeadToast": {
      kind: "toast",
      area: "New project modal",
      text: "Position created — you're its lead",
    },
    "newProjectModal.chooseAOrNameA": {
      kind: "error",
      area: "New project modal",
      text: "Choose a {unitLower} or name a new one",
    },
    "newProjectModal.thatNameIsTooLong": {
      kind: "error",
      area: "New project modal",
      text: "That name is too long — keep it to {limit} characters or fewer",
    },
    "newProjectModal.enterThePositionTitle": {
      kind: "error",
      area: "New project modal",
      text: "Enter the position title",
    },
    "newProjectModal.thatTitleIsTooLong": {
      kind: "error",
      area: "New project modal",
      text: "That title is too long — keep it to {limit} characters or fewer",
    },
    "newProjectModal.theMappingTargetMustFall": {
      kind: "error",
      area: "New project modal",
      text: "The mapping target must fall after the start and by the delivery date",
    },
    "newProjectModal.thisPositionBelongsTo": {
      kind: "description",
      area: "New project modal",
      text: "This position belongs to {name}.",
    },
    "newProjectModal.aNewFromTheCompany": {
      kind: "description",
      area: "New project modal",
      text: "A new {unitLower} from the company database — it is created with the position.",
    },
    "newProjectModal.aNewItIsCreated": {
      kind: "description",
      area: "New project modal",
      text: "A new {unitLower} — it is created with the position.",
    },
    "newProjectModal.defaultsToTodayEditIf": {
      kind: "help",
      area: "New project modal",
      text: "Defaults to today. Edit if the position starts later or was kicked off earlier.",
    },
    "newProjectModal.whenShouldTheUniverseBe": {
      kind: "help",
      area: "New project modal",
      text: "When should the universe be mapped?",
    },
    "newProjectModal.whenDoesTheExpectThe": {
      kind: "help",
      area: "New project modal",
      text: "When does the {unitLower} expect the completed universe map?",
    },
    "newProjectModal.whenDoesTheExpectTheShortlist": {
      kind: "help",
      area: "New project modal",
      text: "When does the {unitLower} expect the shortlist?",
    },
    "positionArchive.itLeavesEveryListOf": {
      kind: "dialog",
      area: "Position archive",
      text: "It leaves every list of positions, the pickers and the counts, for the whole team.",
    },
    "positionArchive.nothingIsDeletedOnlyIts": {
      kind: "dialog",
      area: "Position archive",
      text: "Nothing is deleted. Only its lead can restore it.",
    },
    "positionArchive.restoredToast": { kind: "toast", area: "Position archive", text: "{positionTitle} restored" },
    "projectDrawer.noOneStaffedYet": { kind: "empty-state", area: "Project drawer", text: "No one staffed yet" },
    "projectDrawer.noContactsOnThisPosition": {
      kind: "empty-state",
      area: "Project drawer",
      text: "No {contactsLower} on this position",
    },
    "projectDrawer.archivedToast": { kind: "toast", area: "Project drawer", text: "{positionTitle} archived" },
    "projectDrawer.theTargetDatePassedDay": {
      kind: "banner",
      area: "Project drawer",
      text: "The target date passed {daysAgo} day ago. Move it or close the position.",
    },
    "projectDrawer.theTargetDatePassedDays": {
      kind: "banner",
      area: "Project drawer",
      text: "The target date passed {daysAgo} days ago. Move it or close the position.",
    },
    "projectDrawer.theTargetIsDayAway": {
      kind: "banner",
      area: "Project drawer",
      text: "The target is {daysRemaining} day away and {coveragePercent}% of the universe is mapped.",
    },
    "projectDrawer.theTargetIsDaysAway": {
      kind: "banner",
      area: "Project drawer",
      text: "The target is {daysRemaining} days away and {coveragePercent}% of the universe is mapped.",
    },
    "projectDrawer.activityCouldNotBeLoaded": {
      kind: "description",
      area: "Project drawer",
      text: "Activity could not be loaded.",
    },
    "projectTeamTable.theTeamCouldNotBe": {
      kind: "error",
      area: "Project team table",
      text: "The team could not be loaded. Refresh, or check you still have access to this mandate.",
    },
    "projectTeamTable.noOneStaffsThisMandate": {
      kind: "empty-state",
      area: "Project team table",
      text: "No one staffs this mandate yet.",
    },
    "projectsList.thatListCouldNotBe": {
      kind: "error",
      area: "Projects list",
      text: "That list could not be loaded. Refresh, or check you still have access.",
    },
    "projectsPage.youMayNoLongerHave": {
      kind: "empty-state",
      area: "Projects page",
      text: "You may no longer have access to them, or the request failed. Reload the page, and ask an admin if it keeps happening.",
    },
    "projectsPage.whenSharesAPositionWith": {
      kind: "empty-state",
      area: "Projects page",
      text: "When {positionSharer} shares a position with you, it'll appear here.",
    },
    "projectsPage.whenYourSearchFirmShares": {
      kind: "empty-state",
      area: "Projects page",
      text: "When your search firm shares a position with you, it'll appear here.",
    },
    "projectsPage.aPositionIsOneRole": {
      kind: "description",
      area: "Projects page",
      text: "A position is one role you're filling. You'll write the brief, pick target companies, map the executives at them, and reach out — all in one place.",
    },
    "projectsPage.whenALeadAddsYou": {
      kind: "empty-state",
      area: "Projects page",
      text: "When a lead adds you to a position, it appears here. You can also open one with New position.",
    },
    "projectsPage.noPositionsMatch": { kind: "empty-state", area: "Projects page", text: "No positions match." },
    "projectsPage.nothingFitsThisSearchAnd": {
      kind: "empty-state",
      area: "Projects page",
      text: "Nothing fits this search and stage.",
    },
    "projectsPage.everyPositionHereIsDelivered": {
      kind: "empty-state",
      area: "Projects page",
      text: "Every position here is delivered, closed or archived.",
    },
    "projectsPage.everyPositionHereIsDeliveredOr": {
      kind: "empty-state",
      area: "Projects page",
      text: "Every position here is delivered or closed.",
    },
    "teamAccessPage.contactRemovedFromThisMandateToast": {
      kind: "toast",
      area: "Team access page",
      text: "Contact removed from this mandate",
    },
    "teamAccessPage.isNowALeadOnToast": {
      kind: "toast",
      area: "Team access page",
      text: "{fullName} is now a lead on this position",
    },
    "teamAccessPage.isNowAResearcherToast": {
      kind: "toast",
      area: "Team access page",
      text: "{fullName} is now a researcher",
    },
    "teamAccessPage.removedFromThisPositionToast": {
      kind: "toast",
      area: "Team access page",
      text: "{fullName} removed from this position",
    },
    "teamAccessPage.whoWorksThisMandateOneMember": {
      kind: "description",
      area: "Team access page",
      text: "Who works this mandate and what they can do · {count} member",
    },
    "teamAccessPage.whoWorksThisMandateMembers": {
      kind: "description",
      area: "Team access page",
      text: "Who works this mandate and what they can do · {count} members",
    },
    "teamAccessPage.aMandateAlwaysKeepsAt": {
      kind: "description",
      area: "Team access page",
      text: "A mandate always keeps at least one lead. Leads add members, set their role and decide who on the client side may read it.",
    },
    "teamAccessPage.invitedContactsJoinAutomaticallyOnce": {
      kind: "description",
      area: "Team access page",
      text: "Invited contacts join automatically once they accept — no action needed on your side.",
    },
    "teamAccessPage.youllLoseAccessToThis": {
      kind: "dialog",
      area: "Team access page",
      text: "You'll lose access to this position immediately.",
    },
    "teamAccessPage.theyllLoseAccessToThis": {
      kind: "dialog",
      area: "Team access page",
      text: "They'll lose access to this position.",
    },
    "teamAccessPage.theyllNoLongerBeAble": {
      kind: "dialog",
      area: "Team access page",
      text: "They'll no longer be able to read this position.",
    },
    "teamAccessPage.youreALeadOnThis": {
      kind: "banner",
      area: "Team access page",
      text: "You're a lead on this mandate — you can add members and change their roles.",
    },
    "teamAccessPage.youHaveViewOnlyAccess": {
      kind: "banner",
      area: "Team access page",
      text: "You have view-only access to team roles. Ask a project lead to make changes.",
    },
    "projectsPage.couldntLoadThePositionsTitle": {
      kind: "empty-state",
      area: "Projects page",
      text: "Couldn't load the positions",
    },
    "projectsPage.noPositionsSharedWithYouTitle": {
      kind: "empty-state",
      area: "Projects page",
      text: "No positions shared with you yet",
    },
    "projectsPage.startYourFirstSearchTitle": {
      kind: "empty-state",
      area: "Projects page",
      text: "Start your first search",
    },
    "projectsPage.youreNotOnAnyPositionTitle": {
      kind: "empty-state",
      area: "Projects page",
      text: "You're not on any position yet",
    },
    "projectsPage.noPositionsMatchTitle": { kind: "empty-state", area: "Projects page", text: "No positions match" },
    "projectsPage.noActivePositionsTitle": { kind: "empty-state", area: "Projects page", text: "No active positions" },
    "positionArchive.oneOpenTaskLeaves": {
      kind: "dialog",
      area: "Position archive",
      text: "1 open task leaves My tasks and notifications until it is restored.",
    },
    "positionArchive.openTasksLeave": {
      kind: "dialog",
      area: "Position archive",
      text: "{tasks} open tasks leave My tasks and notifications until it is restored.",
    },
    "projectDrawer.noRecentActivity": { kind: "empty-state", area: "Project drawer", text: "No recent activity" },
    "addTeamMemberModal.addedAsLeadToast": {
      kind: "toast",
      area: "Add team member modal",
      text: "{fullName} added as Lead",
    },
    "addTeamMemberModal.addedAsResearcherToast": {
      kind: "toast",
      area: "Add team member modal",
      text: "{fullName} added as Researcher",
    },
    "addTeamMemberModal.memberAddedAsLeadToast": {
      kind: "toast",
      area: "Add team member modal",
      text: "Member added as Lead",
    },
    "addTeamMemberModal.memberAddedAsResearcherToast": {
      kind: "toast",
      area: "Add team member modal",
      text: "Member added as Researcher",
    },
  },
);
