import { defineWording } from "../../lib/wording/wording";

/** The Business units screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const unitsWording = defineWording(
  "units",
  { page: "Business units" },
  {
    "agencyClientView.whatThisClientDoesUncavas": {
      kind: "help",
      area: "Agency client view",
      text: "What this client does — Uncava's assistant tailors research for its positions to it.",
    },
    "agencyClientView.clientSavedToast": { kind: "toast", area: "Agency client view", text: "Client saved" },
    "clientArchive.archivedToast": { kind: "toast", area: "Client archive", text: "{name} archived" },
    "clientArchive.itLeavesTheListAnd": {
      kind: "dialog",
      area: "Client archive",
      text: "It leaves the {unitsLower} list and the New position picker, for the whole team.",
    },
    "clientArchive.itsArchivedPositionsAndHistory": {
      kind: "dialog",
      area: "Client archive",
      text: "Its archived positions, {contactsLower} and history stay as they are.",
    },
    "clientArchive.nothingIsDeletedAnAdmin": {
      kind: "dialog",
      area: "Client archive",
      text: "Nothing is deleted. An admin can restore it.",
    },
    "clientArchive.restoredToast": { kind: "toast", area: "Client archive", text: "{name} restored" },
    "clientCombobox.couldntReachTheCompanyDatabase": {
      kind: "error",
      area: "Client combobox",
      text: "Couldn't reach the company database.",
    },
    "clientDrawer.savedToast": { kind: "toast", area: "Client drawer", text: "{unit} saved" },
    "clientDrawer.whatThisBusinessUnitDoes": {
      kind: "help",
      area: "Client drawer",
      text: "What this business unit does — Uncava's assistant tailors research for its positions to it. Sectors, competitors or geographies left empty are taken from the firm persona in Settings → General.",
    },
    "clientRecordParts.noOpenPositions": {
      kind: "empty-state",
      area: "Client record parts",
      text: "No open positions.",
    },
    "clientRecordParts.noPositionsYetOpenOne": {
      kind: "empty-state",
      area: "Client record parts",
      text: "No positions yet — open one for this {unitLower}.",
    },
    "clientRecordParts.personaSavedToast": { kind: "toast", area: "Client record parts", text: "{unit} persona saved" },
    "clientRecordParts.inviteSentToToast": {
      kind: "toast",
      area: "Client record parts",
      text: "Invite sent to {email}",
    },
    "clientRecordParts.nameTitleAndWorkEmail": {
      kind: "error",
      area: "Client record parts",
      text: "Name, title and work email are required.",
    },
    "clientRecordParts.enterAValidWorkEmail": {
      kind: "error",
      area: "Client record parts",
      text: "Enter a valid work email address.",
    },
    "clientRecordParts.noContactsYetInviteOne": {
      kind: "empty-state",
      area: "Client record parts",
      text: "No {contactsLower} yet. Invite one to give them access to their positions.",
    },
    "clientRecordParts.invitationReSentToToast": {
      kind: "toast",
      area: "Client record parts",
      text: "Invitation re-sent to {email}",
    },
    "clientRecordParts.invitationCancelledToast": {
      kind: "toast",
      area: "Client record parts",
      text: "Invitation cancelled",
    },
    "clientRecordParts.theLinkSentToStops": {
      kind: "dialog",
      area: "Client record parts",
      text: "The link sent to {email} stops working, and they are taken off this record and any position waiting for them. You can invite them again as a {contactLower} later.",
    },
    "clientsList.thatListCouldNotBe": {
      kind: "error",
      area: "Clients list",
      text: "That list could not be loaded. Refresh, or check you still have access.",
    },
    "clientsList.noMatchClearTheSearch": {
      kind: "empty-state",
      area: "Clients list",
      text: "No {unitsLower} match. Clear the search or add a new one.",
    },
    "companyPicker.typeAtLeastCharactersTo": {
      kind: "description",
      area: "Company picker",
      text: "Type at least {min} characters to search the company database.",
    },
    "companyPicker.couldntReachTheCompanyDatabase": {
      kind: "error",
      area: "Company picker",
      text: "Couldn't reach the company database. Try again.",
    },
    "companyPicker.noCompanyFoundFor": {
      kind: "description",
      area: "Company picker",
      text: "No company found for “{query}”.",
    },
    "companyPicker.enterTheCompanyName": { kind: "error", area: "Company picker", text: "Enter the company name" },
    "newClientModal.isAnArchivedRestoreIt": {
      kind: "error",
      area: "New client modal",
      text: "{name} is an archived {unitLower} — restore it from the Archived list",
    },
    "newClientModal.isAlreadyAUnit": {
      kind: "error",
      area: "New client modal",
      text: "{name} is already a {unitLower}",
    },
    "newClientModal.thatNameIsTooLong": {
      kind: "error",
      area: "New client modal",
      text: "That name is too long — keep it to {limit} characters or fewer",
    },
    "newClientModal.addedInviteSentToToast": {
      kind: "toast",
      area: "New client modal",
      text: "{name} added — invite sent to {contactEmail}",
    },
    "newClientModal.addedAsAToast": { kind: "toast", area: "New client modal", text: "{name} added as a {unitLower}" },
    "newClientModal.allThreeFieldsAreRequired": {
      kind: "error",
      area: "New client modal",
      text: "All three fields are required to send an invite.",
    },
    "newClientModal.enterAValidWorkEmail": {
      kind: "error",
      area: "New client modal",
      text: "Enter a valid work email address.",
    },
    "newClientModal.searchTheCompanyDatabaseFirst": {
      kind: "dialog",
      area: "New client modal",
      text: "Search the company database first — or add a {unitLower} that isn't listed.",
    },
    "newClientModal.nameTheUnitItIsAdded": {
      kind: "dialog",
      area: "New client modal",
      text: "Name the {unitLower} — it is added to your organisation.",
    },
    "newClientModal.isAlreadyAToast": {
      kind: "toast",
      area: "New client modal",
      text: "{name} is already a {unitLower}",
    },
    "clientsPage.youMayNoLongerHave": {
      kind: "empty-state",
      area: "Clients page",
      text: "You may no longer have access to it, or the request failed. Reload the page, and ask an admin if it keeps happening.",
    },
    "clientsPage.couldntLoadTheTitle": {
      kind: "empty-state",
      area: "Clients page",
      text: "Couldn't load the {unitsLower}",
    },
    "clientsPage.addYourFirstTitle": { kind: "empty-state", area: "Clients page", text: "Add your first {unitLower}" },
    "clientArchive.onePositionHereIsStillOpen": {
      kind: "dialog",
      area: "Client archive",
      text: "1 position here is still open. Each one's lead archives it first:",
    },
    "clientArchive.positionsHereAreStillOpen": {
      kind: "dialog",
      area: "Client archive",
      text: "{count} positions here are still open. Each one's lead archives it first:",
    },
  },
);
