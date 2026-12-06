import { defineWording } from "../../lib/wording/wording";

/** The Workspace screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const workspaceWording = defineWording(
  "workspace",
  { page: "Workspace" },
  {
    "firmNameField.possibleMatchBelowOptional": {
      kind: "description",
      area: "Firm name field",
      text: "{count} possible match below, optional",
    },
    "firmNameField.possibleMatchesBelowOptional": {
      kind: "description",
      area: "Firm name field",
      text: "{count} possible matches below, optional",
    },
    "firmNameField.isThisYouOptionalIt": {
      kind: "description",
      area: "Firm name field",
      text: "Is this you? Optional — it fills in your industry and location.",
    },
    "inviteModal.invitationSentToast": { kind: "toast", area: "Invite modal", text: "Invitation sent" },
    "inviteModal.theyreAlreadyAMemberToast": { kind: "toast", area: "Invite modal", text: "They're already a member" },
    "inviteModal.enterAnEmailAddress": { kind: "error", area: "Invite modal", text: "Enter an email address" },
    "inviteModal.theyllGetAccessWhenThey": {
      kind: "help",
      area: "Invite modal",
      text: "They'll get access when they accept.",
    },
    "inviteTeamForm.onePersonWasAlreadyAMemberToast": {
      kind: "toast",
      area: "Invite team form",
      text: "1 person was already a member, so not invited again",
    },
    "inviteTeamForm.peopleWereAlreadyAMemberToast": {
      kind: "toast",
      area: "Invite team form",
      text: "{skipped} people were already a member, so not invited again",
    },
    "inviteTeamForm.whoeverCreatesAPositionLeads": {
      kind: "description",
      area: "Invite team form",
      text: "Whoever creates a position leads it and adds its team.",
    },
    "memberManagement.roleUpdatedToast": { kind: "toast", area: "Member management", text: "Role updated" },
    "memberManagement.youreTheOnlyAdminMake": {
      kind: "dialog",
      area: "Member management",
      text: "You're the only admin. Make someone else an admin first, so the workspace keeps one.",
    },
    "memberManagement.youllNoLongerManageThe": {
      kind: "dialog",
      area: "Member management",
      text: "You'll no longer manage the team, billing or workspace settings. Another admin can make you one again.",
    },
    "memberManagement.youLeftTheWorkspaceToast": {
      kind: "toast",
      area: "Member management",
      text: "You left the workspace",
    },
    "memberManagement.removedToast": { kind: "toast", area: "Member management", text: "{fullName} removed" },
    "memberManagement.youllLoseAccessToThis": {
      kind: "dialog",
      area: "Member management",
      text: "You'll lose access to this workspace and everything in it.",
    },
    "memberManagement.losesAccessImmediatelyIfThey": {
      kind: "dialog",
      area: "Member management",
      text: "{fullName} loses access immediately. If they lead live positions, hand those over first.",
    },
    "memberManagement.invitationReSentToToast": {
      kind: "toast",
      area: "Member management",
      text: "Invitation re-sent to {email}",
    },
    "memberManagement.invitationRevokedToast": { kind: "toast", area: "Member management", text: "Invitation revoked" },
    "memberManagement.theLinkInTheirEmail": {
      kind: "dialog",
      area: "Member management",
      text: "The link in their email will stop working. You can invite them again later.",
    },
    "membersList.theRosterCouldNotBe": {
      kind: "error",
      area: "Members list",
      text: "The roster could not be loaded. Refresh, or check you still have access.",
    },
    "membersList.noMembersMatchTheseFilters": {
      kind: "empty-state",
      area: "Members list",
      text: "No members match these filters.",
    },
    "membersList.noOneIsOnThe": { kind: "empty-state", area: "Members list", text: "No one is on the roster yet." },
    "newWorkspaceModal.aSeparateWorkspaceWithIts": {
      kind: "description",
      area: "New workspace modal",
      text: "A separate workspace with its own positions and team — you'll be its admin",
    },
    "newWorkspaceModal.optionalInvitePeopleLaterFrom": {
      kind: "description",
      area: "New workspace modal",
      text: "Optional — invite people later from Team",
    },
    "organisationForm.couldNotLoadTheSign": {
      kind: "error",
      area: "Organisation form",
      text: "Could not load the sign-up details. Check your connection and try again.",
    },
    "teamPage.eachPositionHasItsOwn": {
      kind: "description",
      area: "Team page",
      text: "Each position has its own lead",
    },
    "teamPage.youMayNoLongerHave": {
      kind: "empty-state",
      area: "Team page",
      text: "You may no longer have access to it, or the request failed. Reload the page, and ask an admin if it keeps happening.",
    },
    "teamPage.couldntLoadTheRosterTitle": { kind: "empty-state", area: "Team page", text: "Couldn't load the roster" },
    "memberManagement.couldntLoadTheInvitationsWaiting": {
      kind: "error",
      area: "Member management",
      text: "Couldn't load the invitations waiting to be accepted.",
    },
    "memberManagement.oneInvitationIsWaiting": {
      kind: "description",
      area: "Member management",
      text: "1 invitation is waiting to be accepted. An admin manages them.",
    },
    "memberManagement.invitationsAreWaiting": {
      kind: "description",
      area: "Member management",
      text: "{count} invitations are waiting to be accepted. An admin manages them.",
    },
    "invitationDelivery.theInvitationToAddressIsSavedToast": {
      kind: "toast",
      area: "Invitation delivery",
      text: "The invitation to {address} is saved, but the email didn't go out. Resend it from Team.",
    },
    "invitationDelivery.theInvitationToPeopleIsSavedToast": {
      kind: "toast",
      area: "Invitation delivery",
      text: "The invitation to {count} people is saved, but the email didn't go out. Resend it from Team.",
    },
  },
);
