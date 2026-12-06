import { defineWording } from "../../lib/wording/wording";

/** The Settings screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const settingsWording = defineWording(
  "settings",
  { page: "Settings" },
  {
    "accountDataCards.yourAccountAsAJson": {
      kind: "description",
      area: "Account data cards",
      text: "Your account as a JSON file: your profile, the workspaces you belong to, sign-ins, API keys and connected AI apps. What you added inside a workspace belongs to that workspace; its admin can export it.",
    },
    "accountDataCards.youLeaveEveryWorkspaceAnd": {
      kind: "description",
      area: "Account data cards",
      text: "You leave every workspace and your sign-in is deleted. This cannot be undone.",
    },
    "activeSessionsCard.yourSessionsCouldNotBe": {
      kind: "description",
      area: "Active sessions card",
      text: "Your sessions could not be loaded. Reload the page to try again.",
    },
    "aiOnPeopleCard.aiOnPeopleSavedToast": { kind: "toast", area: "AI on people card", text: "AI on people saved" },
    "aiOnPeopleCard.whatTheAiMayWork": {
      kind: "description",
      area: "AI on people card",
      text: "What the AI may work out about the people you hold.",
    },
    "aiOnPeopleCard.aConsultantReviewsEverySuggestion": {
      kind: "description",
      area: "AI on people card",
      text: "A consultant reviews every suggestion and decides.",
    },
    "aiOnPeopleCard.uncavaNeverGuessesAPersons": {
      kind: "description",
      area: "AI on people card",
      text: "Uncava never guesses a person's nationality or gender.",
    },
    "auditLogPanel.exportedAsACsvRecordedToast": {
      kind: "toast",
      area: "Audit log panel",
      text: "Exported as a CSV — recorded in the audit log",
    },
    "auditLogPanel.signInsChangesToMembers": {
      kind: "description",
      area: "Audit log panel",
      text: "Sign-ins, changes to members and access, exports and downloads, settings, API keys and AI apps, and outreach in this workspace.",
    },
    "auditLogPanel.noActivityMatchesTheseFilters": {
      kind: "description",
      area: "Audit log panel",
      text: "No activity matches these filters. Widen the dates or pick another category.",
    },
    "calendarSyncCard.calendarsSyncThroughRecallToast": {
      kind: "toast",
      area: "Calendar sync card",
      text: "Calendars sync through Recall",
    },
    "calendarSyncCard.calendarsAreReadDirectlyToast": {
      kind: "toast",
      area: "Calendar sync card",
      text: "Calendars are read directly",
    },
    "calendarSyncCard.howMeetingsWithCandidatesReach": {
      kind: "description",
      area: "Calendar sync card",
      text: "How meetings with candidates reach their drawer.",
    },
    "calendarSyncCard.recallIsntAvailableForYour": {
      kind: "description",
      area: "Calendar sync card",
      text: "Recall isn't available for your workspace yet, so calendars are read directly whichever you choose.",
    },
    "candidatePrivacyCard.yourJurisdictionAsksForConsent": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Your jurisdiction asks for consent. The uses below are what candidates are asked to agree to.",
    },
    "candidatePrivacyCard.saveYourFirmsNamePrivacy": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Save your firm's name, privacy contact and notice link to choose a mode.",
    },
    "candidatePrivacyCard.candidatesAreToldAndAsked": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Candidates are told you hold their details, and can be asked to agree to the uses below, one at a time.",
    },
    "candidatePrivacyCard.candidatesAreToldNotAsked": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Candidates are told you hold their details. Nobody is asked for consent.",
    },
    "candidatePrivacyCard.enterToDaysNeverAsks": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Enter 0 to 90 days. 0 never asks again.",
    },
    "candidatePrivacyCard.neverAskedAgainConsentSimply": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Never asked again: consent simply ends on its date.",
    },
    "candidatePrivacyCard.theCandidateGetsOneEmail": {
      kind: "description",
      area: "Candidate privacy card",
      text: "The candidate gets one email {days} days before their consent ends. 0 never asks again.",
    },
    "candidatePrivacyCard.enterAnEmailAddress": {
      kind: "error",
      area: "Candidate privacy card",
      text: "Enter an email address",
    },
    "candidatePrivacyCard.enterALinkStartingWith": {
      kind: "error",
      area: "Candidate privacy card",
      text: "Enter a link starting with https://",
    },
    "candidatePrivacyCard.enterToDays": {
      kind: "error",
      area: "Candidate privacy card",
      text: "Enter 0 to 90 days",
    },
    "candidatePrivacyCard.downloadingTheConsentRegisterAsToast": {
      kind: "toast",
      area: "Candidate privacy card",
      text: "Downloading the consent register as a CSV — recorded in the audit log",
    },
    "candidatePrivacyCard.candidatePrivacySavedToast": {
      kind: "toast",
      area: "Candidate privacy card",
      text: "Candidate privacy saved",
    },
    "candidatePrivacyCard.whileItsGivenTheCandidate": {
      kind: "description",
      area: "Candidate privacy card",
      text: "While it's given, the candidate is kept past your retention period.",
    },
    "candidatePrivacyCard.askedForOnePositionAt": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Asked for one position at a time. The email says \"a confidential client\" unless you name the {unitLower}.",
    },
    "candidatePrivacyCard.recordedOnlyUncavaSendsNo": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Recorded only. Uncava sends no updates: it tells you who agreed to yours.",
    },
    "candidatePrivacyCard.whatThePeopleYouHold": {
      kind: "description",
      area: "Candidate privacy card",
      text: "What the people you hold are told about who keeps their data, and why.",
    },
    "candidatePrivacyCard.consentRequestsStayOnIn": {
      kind: "help",
      area: "Candidate privacy card",
      text: "Consent requests stay on in this jurisdiction, until counsel confirms otherwise.",
    },
    "candidatePrivacyCard.whereYourFirmIsRegulated": {
      kind: "help",
      area: "Candidate privacy card",
      text: "Where your firm is regulated. A UAE jurisdiction requires consent requests.",
    },
    "candidatePrivacyCard.namedAsTheControllerIn": {
      kind: "help",
      area: "Candidate privacy card",
      text: "Named as the controller in every privacy notice and outreach email.",
    },
    "candidatePrivacyCard.repliesToAPrivacyNotice": {
      kind: "help",
      area: "Candidate privacy card",
      text: "Replies to a privacy notice go here.",
    },
    "candidatePrivacyCard.theLinkOfVersionTo": {
      kind: "help",
      area: "Candidate privacy card",
      text: "The link of version {noticeVersion}. To change it, publish a new version below.",
    },
    "candidatePrivacyCard.yourFirmsOwnPrivacyNotice": {
      kind: "help",
      area: "Candidate privacy card",
      text: "Your firm's own privacy notice. Every notice and outreach email links to it.",
    },
    "candidatePrivacyCard.recordedForEveryCandidateUnless": {
      kind: "help",
      area: "Candidate privacy card",
      text: "Recorded for every candidate unless someone records another basis on them.",
    },
    "candidatePrivacyCard.eachIsAskedOnIts": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Each is asked on its own, with nothing ticked. No answer changes nothing.",
    },
    "candidatePrivacyCard.everyRequestAndAnswerAs": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Every request and answer, as a CSV.",
    },
    "candidatePrivacyCard.fillInYourFirmsName": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Fill in your firm's name, a privacy contact and your notice link before anyone can send a privacy notice.",
    },
    "candidatePrivacyCard.privacyNoticesAndConsentRequests": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Privacy notices and consent requests go from Uncava in {controllerName}'s name, and replies reach your privacy contact. Each answer is recorded on the candidate.",
    },
    "candidatePrivacyCard.privacyNoticesGoFromUncava": {
      kind: "description",
      area: "Candidate privacy card",
      text: "Privacy notices go from Uncava in {controllerName}'s name, and replies reach your privacy contact.",
    },
    "candidateRetentionCard.howLongACandidateStays": {
      kind: "description",
      area: "Candidate retention card",
      text: "How long a candidate stays once nobody is working with them.",
    },
    "candidateRetentionCard.inConsentModeEachCandidate": {
      kind: "description",
      area: "Candidate retention card",
      text: "In consent mode each candidate is listed for review by their consent:",
    },
    "candidateRetentionCard.theLongestClockWinsThe": {
      kind: "description",
      area: "Candidate retention card",
      text: "The longest clock wins. The period above applies only while you send notices without asking for consent.",
    },
    "changePasswordForm.couldNotReachUncavaCheck": {
      kind: "error",
      area: "Change password form",
      text: "Could not reach Uncava. Check your connection and try again.",
    },
    "contactLookupCard.contactLookupTurnedOnToast": {
      kind: "toast",
      area: "Contact lookup card",
      text: "Contact lookup turned on",
    },
    "contactLookupCard.contactLookupTurnedOffToast": {
      kind: "toast",
      area: "Contact lookup card",
      text: "Contact lookup turned off",
    },
    "contactLookupCard.whetherYourTeamMayLook": {
      kind: "description",
      area: "Contact lookup card",
      text: "Whether your team may look up a person's private email and phone.",
    },
    "contactLookupCard.letsAConsultantLookUp": {
      kind: "description",
      area: "Contact lookup card",
      text: "Lets a consultant look up a person's private email and phone from their LinkedIn profile. Each lookup uses credits.",
    },
    "contactLookupCard.offForWorkspacesInYour": {
      kind: "description",
      area: "Contact lookup card",
      text: "Off for workspaces in your firm's jurisdiction until the data provider confirms in writing how it collected these details. Uncava turns it back on once that is settled.",
    },
    "contactLookupCard.turningItOffKeepsEvery": {
      kind: "description",
      area: "Contact lookup card",
      text: "Turning it off keeps every email and phone already found.",
    },
    "copyableValue.copiedToast": { kind: "toast", area: "Copyable value", text: "{what} copied" },
    "copyableValue.couldntCopySelectItAndToast": {
      kind: "toast",
      area: "Copyable value",
      text: "Couldn't copy — select it and copy it yourself",
    },
    "createApiKeyModal.whatWillUseItSo": {
      kind: "help",
      area: "Create API key modal",
      text: "What will use it, so whoever revokes it later knows what stops.",
    },
    "createApiKeyModal.stopsWorkingOnCreateA": {
      kind: "help",
      area: "Create API key modal",
      text: "Stops working on {expiryDate}. Create a new key before then to keep a tool connected.",
    },
    "deleteAccountModal.onlyAdminOfOneWorkspace": {
      kind: "description",
      area: "Delete account modal",
      text: "You're the only admin of the workspace below. Make someone else an admin there, or delete the workspace, then come back.",
    },
    "deleteAccountModal.onlyAdminOfSeveralWorkspaces": {
      kind: "description",
      area: "Delete account modal",
      text: "You're the only admin of the workspaces below. Make someone else an admin in each, or delete it, then come back.",
    },
    "deleteAccountModal.youreItsOnlyAdmin": {
      kind: "description",
      area: "Delete account modal",
      text: "You're its only admin",
    },
    "deleteAccountModal.youLeaveNowAndAre": {
      kind: "dialog",
      area: "Delete account modal",
      text: "You leave {workspaces} now, and are signed out everywhere.",
    },
    "deleteAccountModal.youAreSignedOutEverywhere": {
      kind: "dialog",
      area: "Delete account modal",
      text: "You are signed out everywhere.",
    },
    "deleteAccountModal.yourSignInProfileSessions": {
      kind: "dialog",
      area: "Delete account modal",
      text: "Your sign-in, profile, sessions, API keys and connected AI apps are deleted.",
    },
    "deleteAccountModal.theNotesCandidatesAndPositions": {
      kind: "dialog",
      area: "Delete account modal",
      text: "The notes, candidates and positions you worked on stay with each workspace, shown as a former member's.",
    },
    "deleteAccountModal.signInWithTheAccount": {
      kind: "error",
      area: "Delete account modal",
      text: "Sign in with the account you use for {email}.",
    },
    "deleteAccountModal.thereIsNoPasswordTo": {
      kind: "description",
      area: "Delete account modal",
      text: "There is no password to type. Sign out and back in, then delete your account within 10 minutes.",
    },
    "deleteAccountModal.youSignInWithSo": {
      kind: "description",
      area: "Delete account modal",
      text: "You sign in with {providers}, so there is no password to type. Sign in again to show it's you.",
    },
    "disconnectAiAppModal.yourAppLosesAccessAtOnce": {
      kind: "dialog",
      area: "Disconnect AI app modal",
      text: "{clientName} loses access at once; its next request is refused. What it already read cannot be taken back. It can ask to connect again, and you will see the consent screen.",
    },
    "disconnectAiAppModal.theirAppLosesAccessAtOnce": {
      kind: "dialog",
      area: "Disconnect AI app modal",
      text: "{ownerName}'s {clientName} loses access at once; its next request is refused. What it already read cannot be taken back. It can ask to connect again, and {ownerName} will see the consent screen.",
    },
    "dueForDeletionCard.keptForAnotherMonthsToast": {
      kind: "toast",
      area: "Due for deletion card",
      text: "{peopleCount} kept for another {savedMonths} months",
    },
    "dueForDeletionCard.selectPeopleToActOn": {
      kind: "description",
      area: "Due for deletion card",
      text: "Select people to act on",
    },
    "dueForDeletionCard.selected": {
      kind: "description",
      area: "Due for deletion card",
      text: "{chosenCount} selected",
    },
    "dueForDeletionCard.showingTheUntouchedLongestOf": {
      kind: "description",
      area: "Due for deletion card",
      text: "Showing the {peopleCount} untouched longest of {total}. Keep or delete them to see the rest.",
    },
    "dueForDeletionCard.nobodyIsDueForDeletion": {
      kind: "description",
      area: "Due for deletion card",
      text: "Nobody is due for deletion",
    },
    "dueForDeletionCard.theAuditLogRecordsThat": {
      kind: "dialog",
      area: "Due for deletion card",
      text: "The audit log records that they were deleted under your retention period, never their names. Copies in Uncava's backups age out within 30 days.",
    },
    "dueForDeletionCard.noneLive": {
      kind: "description",
      area: "Due for deletion card",
      text: "{positions} · none live",
    },
    "enableTwoFactorModal.scanTheQrCodeWith": {
      kind: "description",
      area: "Enable two factor modal",
      text: "Scan the QR code with your authenticator app, then enter the 6-digit code it shows.",
    },
    "exitReasonsCard.reasonAddedTickWhereIt": {
      kind: "toast",
      area: "Exit reasons card",
      text: "Reason added. Tick where it is offered",
    },
    "exitReasonsCard.renamedEverywhereItIsOffered": {
      kind: "toast",
      area: "Exit reasons card",
      text: "Renamed everywhere it is offered",
    },
    "exitReasonsCard.whenSomeoneIsMovedTo": {
      kind: "description",
      area: "Exit reasons card",
      text: "When someone is moved to a status out of process, Uncava asks why, from the reasons ticked for that status. A status with no reasons asks for none. Reasons are seen by your team only, never by a client.",
    },
    "exitReasonsCard.noNoteAskedFor": { kind: "toast", area: "Exit reasons card", text: "No note asked for" },
    "exitReasonsCard.aNoteIsAskedFor": {
      kind: "toast",
      area: "Exit reasons card",
      text: "A note is asked for beside it",
    },
    "exitReasonsCard.retiredCandidatesGivenItKeep": {
      kind: "toast",
      area: "Exit reasons card",
      text: "Retired. Candidates given it keep it",
    },
    "exitReasonsCard.candidatesGivenItKeepIt": {
      kind: "description",
      area: "Exit reasons card",
      text: "Candidates given it keep it; it is offered no more",
    },
    "exitReasonsCard.notOfferedAtAnyStatus": {
      kind: "description",
      area: "Exit reasons card",
      text: "Not offered at any status yet",
    },
    "integrationCard.titleUsesTheSharedAppToast": {
      kind: "toast",
      area: "Integration card",
      text: "{title} uses the shared app",
    },
    "integrationCard.secretReplacedAcceptedIt": {
      kind: "toast",
      area: "Integration card",
      text: "Secret replaced. {short} accepted it",
    },
    "integrationCard.usesYourOwnAppToast": {
      kind: "toast",
      area: "Integration card",
      text: "{title} uses your own app. {short} accepted the keys",
    },
    "integrationCard.uncavasSharedAppIsntAvailable": {
      kind: "description",
      area: "Integration card",
      text: "Uncava's shared {short} app isn't available yet. Use your own app to connect now.",
    },
    "noticeVersionsBlock.noticePublishedRecordedInTheToast": {
      kind: "toast",
      area: "Notice versions block",
      text: "Notice {version} published — recorded in the audit log",
    },
    "noticeVersionsBlock.noVersionPublishedYetTellings": {
      kind: "empty-state",
      area: "Notice versions block",
      text: "No version published yet. Tellings and consents are recorded without one until you publish the first.",
    },
    "noticeVersionsBlock.aNameYouWillRecognise": {
      kind: "help",
      area: "Notice versions block",
      text: "A name you will recognise, up to 32 characters. It cannot be reused.",
    },
    "noticeVersionsBlock.fromNowOnEveryNotice": {
      kind: "description",
      area: "Notice versions block",
      text: "From now on every notice, outreach email and consent records this version. People told before keep the version they saw.",
    },
    "ownAppParts.calendarSyncIsOnRecall": {
      kind: "description",
      area: "Own app parts",
      text: "Calendar sync is on Recall, so Recall.ai holds a copy of these keys for each connected calendar. A secret saved here replaces every copy.",
    },
    "ownAppSetupForm.nothingWasSaved": { kind: "description", area: "Own app setup form", text: "Nothing was saved." },
    "ownAppSetupForm.yourDirectorysIdOrPrimary": {
      kind: "help",
      area: "Own app setup form",
      text: "Your directory's ID or primary domain, from the app's Overview.",
    },
    "ownAppSetupForm.theExpiresColumnInCertificates": {
      kind: "help",
      area: "Own app setup form",
      text: "The Expires column in Certificates & secrets. Entra allows 24 months at most; we email you 30 and 7 days before.",
    },
    "ownAppSetupForm.yourOwnAppsKeysCant": {
      kind: "description",
      area: "Own app setup form",
      text: "Your own app's keys can't be stored for your workspace yet. Use the shared app for now, or contact Uncava support.",
    },
    "pipelineRetireDialog.itWontBeOfferedAgain": {
      kind: "description",
      area: "Pipeline retire dialog",
      text: "It won't be offered again. Nothing is deleted.",
    },
    "pipelineStageCard.renamedOnEveryPosition": {
      kind: "toast",
      area: "Pipeline stage card",
      text: "Renamed on every position",
    },
    "pipelineStatusList.statusAddedToast": { kind: "toast", area: "Pipeline status list", text: "Status added" },
    "pipelineStatusList.noStatusesYetTheFirst": {
      kind: "empty-state",
      area: "Pipeline status list",
      text: "No statuses yet. The first one you add becomes the default.",
    },
    "pipelineStatusList.statusRetiredCandidatesWhoHold": {
      kind: "toast",
      area: "Pipeline status list",
      text: "Status retired; candidates who hold it keep it",
    },
    "pipelineStatusList.outOfProcessWhoeverHolds": {
      kind: "toast",
      area: "Pipeline status list",
      text: "Out of process; whoever holds it leaves the board's columns",
    },
    "pipelineStatusList.backInProcessWhoeverHolds": {
      kind: "toast",
      area: "Pipeline status list",
      text: "Back in process; whoever holds it returns to its stage",
    },
    "pipelineStatusList.renamedOnEveryPosition": {
      kind: "toast",
      area: "Pipeline status list",
      text: "Renamed on every position",
    },
    "pipelineStatusList.whoeverHoldsItReturnsTo": {
      kind: "description",
      area: "Pipeline status list",
      text: "Whoever holds it returns to {stageLabel}",
    },
    "pipelineStatusList.theDefaultStaysInProcess": {
      kind: "description",
      area: "Pipeline status list",
      text: "The default stays in process",
    },
    "pipelineStatusList.whoeverHoldsItMovesOut": {
      kind: "description",
      area: "Pipeline status list",
      text: "Whoever holds it moves out of process",
    },
    "pipelineStatusList.stopOfferingItCandidatesKeep": {
      kind: "description",
      area: "Pipeline status list",
      text: "Stop offering it; candidates keep it",
    },
    "pipelineStatusList.theyMoveOutOfProcess": {
      kind: "description",
      area: "Pipeline status list",
      text: "They move out of process on every position, and any live sequence stops before its next email. Nothing is deleted, and you can bring the status back into the process at any time.",
    },
    "profileForm.couldNotReachUncavaCheck": {
      kind: "error",
      area: "Profile form",
      text: "Could not reach Uncava. Check your connection and try again.",
    },
    "profileForm.yourSignInAddressAsk": {
      kind: "help",
      area: "Profile form",
      text: "Your sign-in address — ask an admin to change it",
    },
    "profileForm.shownInYourEmailSignature": {
      kind: "help",
      area: "Profile form",
      text: "Shown in your email signature",
    },
    "profileForm.yourOwnProfilePage": { kind: "help", area: "Profile form", text: "Your own profile page" },
    "profileForm.yourTimeZoneFollowsThis": {
      kind: "description",
      area: "Profile form",
      text: "Your time zone follows this device unless you pick one, and the formats are your workspace's unless you choose your own. Your choice applies in every workspace you belong to.",
    },
    "profileForm.sequencesScheduledEmailsAndYour": {
      kind: "help",
      area: "Profile form",
      text: "Sequences, scheduled emails and your daily digest follow this clock",
    },
    "profileForm.noTimeZoneMatches": { kind: "description", area: "Profile form", text: "No time zone matches" },
    "profileIdentityRow.yourPhotoComesFromYour": {
      kind: "description",
      area: "Profile identity row",
      text: "Your photo comes from your organisation's sign-in",
    },
    "profilePhotoDialog.dragToPositionZoomTo": {
      kind: "description",
      area: "Profile photo dialog",
      text: "Drag to position, zoom to fit your face",
    },
    "recoveryCodesModal.recoveryCodesCopiedToast": {
      kind: "toast",
      area: "Recovery codes modal",
      text: "Recovery codes copied",
    },
    "recoveryCodesModal.couldntCopySelectThemAndToast": {
      kind: "toast",
      area: "Recovery codes modal",
      text: "Couldn't copy — select them and copy them yourself",
    },
    "recoveryCodesModal.ifYouLoseYourPhone": {
      kind: "dialog",
      area: "Recovery codes modal",
      text: "If you lose your phone, sign in with one of these instead of a code. Each works once.",
    },
    "renewalEmailBlock.renewalEmailSavedRecordedIn": {
      kind: "toast",
      area: "Renewal email block",
      text: "Renewal email saved — recorded in the audit log",
    },
    "renewalEmailBlock.backToUncavasWording": {
      kind: "toast",
      area: "Renewal email block",
      text: "Back to Uncava's wording",
    },
    "renewalEmailBlock.notAVariableUseOne": {
      kind: "description",
      area: "Renewal email block",
      text: "Not a variable: {variables}. Use one of those offered.",
    },
    "renewalEmailBlock.fromViaUncava": {
      kind: "description",
      area: "Renewal email block",
      text: "From: {firmName} via Uncava",
    },
    "renewalEmailBlock.alwaysAddedTheChooseYour": {
      kind: "description",
      area: "Renewal email block",
      text: "Always added: the Choose your answer button, how we use AI, your privacy notice and their rights, and the footer naming {firmName}.",
    },
    "revealApiKeyModal.keyCopiedToast": { kind: "toast", area: "Reveal API key modal", text: "Key copied" },
    "revealApiKeyModal.couldntCopySelectItAndToast": {
      kind: "toast",
      area: "Reveal API key modal",
      text: "Couldn't copy — select it and copy it yourself",
    },
    "revealApiKeyModal.isReadyPasteItInto": {
      kind: "dialog",
      area: "Reveal API key modal",
      text: "{name} is ready. Paste it into the tool that will use it.",
    },
    "revokeApiKeyModal.everyIntegrationUsingThisWorkspace": {
      kind: "description",
      area: "Revoke API key modal",
      text: "Every integration using this workspace key stops at once. This cannot be undone; create a new key to reconnect them.",
    },
    "revokeApiKeyModal.anythingUsingThisKeyStops": {
      kind: "description",
      area: "Revoke API key modal",
      text: "Anything using this key stops at once. This cannot be undone; create a new key to reconnect it.",
    },
    "revokeApiKeyModal.anythingUsingTheirKeyStops": {
      kind: "description",
      area: "Revoke API key modal",
      text: "Anything using {ownerName}'s key stops at once. This cannot be undone; create a new key to reconnect it.",
    },
    "savedOwnApp.replacingItKeepsWorkingUntil": {
      kind: "description",
      area: "Saved own app",
      text: "Replacing {masked}. It keeps working until you save.",
    },
    "savedOwnApp.savedSecretEnding": {
      kind: "description",
      area: "Saved own app",
      text: "Saved secret ending {secretHint}",
    },
    "savedOwnApp.savedSecret": { kind: "description", area: "Saved own app", text: "Saved secret" },
    "savedOwnApp.theClientSecretExpiredOn": {
      kind: "description",
      area: "Saved own app",
      text: "The client secret expired on {date}.",
    },
    "savedOwnApp.theClientSecretExpiresToday": {
      kind: "description",
      area: "Saved own app",
      text: "The client secret expires today.",
    },
    "savedOwnApp.theClientSecretExpiresOn": {
      kind: "description",
      area: "Saved own app",
      text: "The client secret expires on {date}, in {dayCount}.",
    },
    "savedOwnApp.mailCalendarsAndLinksThrough": {
      kind: "description",
      area: "Saved own app",
      text: "Mail, calendars and links through this app stop until a new secret is saved. Replace it below.",
    },
    "savedOwnApp.addANewSecretIn": {
      kind: "description",
      area: "Saved own app",
      text: "Add a new secret in Certificates & secrets, then Replace it below. The old one works until you do.",
    },
    "savedOwnApp.acceptedTheseKeysToast": { kind: "toast", area: "Saved own app", text: "{short} accepted these keys" },
    "savedOwnApp.stillRefusesTheseKeysToast": {
      kind: "toast",
      area: "Saved own app",
      text: "{short} still refuses these keys",
    },
    "savedOwnApp.refusedTheseKeysToast": { kind: "toast", area: "Saved own app", text: "{short} refused these keys" },
    "savedOwnApp.checkingTheseKeysWith": {
      kind: "description",
      area: "Saved own app",
      text: "Checking these keys with {short}…",
    },
    "savedOwnApp.refusedTheseKeysTheSecret": {
      kind: "description",
      area: "Saved own app",
      text: "{short} refused these keys ({refusal}: the secret is wrong, or was deleted in {secretHome}). Replace it with a current one; until then mail and calendars through this app wait.",
    },
    "savedOwnApp.acceptedTheseKeysChecked": {
      kind: "description",
      area: "Saved own app",
      text: "{short} accepted these keys · checked {timeAgo}",
    },
    "savedOwnApp.theseKeysHaventBeenChecked": {
      kind: "description",
      area: "Saved own app",
      text: "These keys haven't been checked with {short} yet.",
    },
    "savedOwnApp.aNewSecretHasIts": {
      kind: "help",
      area: "Saved own app",
      text: "A new secret has its own expiry. Entra allows 24 months at most.",
    },
    "savedOwnApp.theSavedSecretIsUnchanged": {
      kind: "description",
      area: "Saved own app",
      text: "The saved secret is unchanged.",
    },
    "statusAutomationCard.savedForTheWholeWorkspaceToast": {
      kind: "toast",
      area: "Status automation card",
      text: "Saved for the whole workspace",
    },
    "statusAutomationCard.whenOutreachMovesOnUncava": {
      kind: "description",
      area: "Status automation card",
      text: "When outreach moves on, Uncava moves the candidate to the status you choose, on every position. Only ever forward, and never from a status out of process: someone a consultant already moved further, or ruled out, keeps their place.",
    },
    "subprocessorChangesCard.uncavaTellsYouDaysBefore": {
      kind: "description",
      area: "Subprocessor changes card",
      text: "Uncava tells you 30 days before a new sub-processor handles your workspace's data. You can object before it takes effect.",
    },
    "subprocessorChangesCard.noChangesAnnounced": {
      kind: "description",
      area: "Subprocessor changes card",
      text: "No changes announced.",
    },
    "subprocessorChangesCard.inEffectSince": {
      kind: "description",
      area: "Subprocessor changes card",
      text: "In effect since {date}",
    },
    "subprocessorChangesCard.takesEffect": {
      kind: "description",
      area: "Subprocessor changes card",
      text: "Takes effect {date}",
    },
    "subprocessorChangesCard.objectionSentUncavaWillContactToast": {
      kind: "toast",
      area: "Subprocessor changes card",
      text: "Objection sent. Uncava will contact you about {provider}",
    },
    "subprocessorChangesCard.itTookEffectOn": {
      kind: "dialog",
      area: "Subprocessor changes card",
      text: "It took effect on {when}.",
    },
    "subprocessorChangesCard.itTakesEffectOn": {
      kind: "dialog",
      area: "Subprocessor changes card",
      text: "It takes effect on {when}.",
    },
    "subprocessorChangesCard.uncavaWillContactYouAbout": {
      kind: "help",
      area: "Subprocessor changes card",
      text: "Uncava will contact you about it before the change takes effect.",
    },
    "suppressionListCard.removedFromTheSuppressionListToast": {
      kind: "toast",
      area: "Suppression list card",
      text: "Removed from the suppression list",
    },
    "suppressionListCard.peopleWhoMustNeverBe": {
      kind: "description",
      area: "Suppression list card",
      text: "People who must never be added again. The browser plugin, imports, Find executives, People search and adding by hand all check it first, and stop.",
    },
    "suppressionListCard.eachEntryIsKeptAs": {
      kind: "description",
      area: "Suppression list card",
      text: "Each entry is kept as a one-way hash of a LinkedIn profile or an email address, so the list can't be read back into names. Only the note you leave says who an entry is for.",
    },
    "suppressionListCard.nobodyIsOnTheList": {
      kind: "description",
      area: "Suppression list card",
      text: "Nobody is on the list. A permanent deletion can add someone, or you can add them here.",
    },
    "suppressionListCard.everyEntryAddedOrRemoved": {
      kind: "description",
      area: "Suppression list card",
      text: "Every entry added or removed is recorded in the audit log.",
    },
    "suppressionListCard.theAuditLogRecordsThat": {
      kind: "dialog",
      area: "Suppression list card",
      text: "The audit log records that you removed it.",
    },
    "suppressionListCard.addedTheProfileAndTheToast": {
      kind: "toast",
      area: "Suppression list card",
      text: "Added the profile and the email to the suppression list",
    },
    "suppressionListCard.addedToTheSuppressionListToast": {
      kind: "toast",
      area: "Suppression list card",
      text: "Added to the suppression list",
    },
    "suppressionListCard.nobodyInYourWorkspaceCan": {
      kind: "description",
      area: "Suppression list card",
      text: "Nobody in your workspace can add this person again. Someone already on file stays until you delete them from Candidates.",
    },
    "suppressionListCard.giveOneOrBothThey": {
      kind: "help",
      area: "Suppression list card",
      text: "Give one or both. They are hashed when you save, and Uncava keeps nothing it could read back.",
    },
    "timeZoneMoveNotice.stayingOnTimeToast": {
      kind: "toast",
      area: "Time zone move notice",
      text: "Staying on {zoneCity} time",
    },
    "timeZoneMoveNotice.nowOnTimeSequencesYour": {
      kind: "banner",
      area: "Time zone move notice",
      text: "Now on {zoneCity} time. Sequences, your digest and booking hours follow it.",
    },
    "twoFactorCard.twoFactorAuthenticationIsOnToast": {
      kind: "toast",
      area: "Two factor card",
      text: "Two-factor authentication is on",
    },
    "twoFactorCard.twoFactorAuthenticationIsOffToast": {
      kind: "toast",
      area: "Two factor card",
      text: "Two-factor authentication is off",
    },
    "twoFactorCard.requireACodeFromYour": {
      kind: "description",
      area: "Two factor card",
      text: "Require a code from your authenticator app when signing in.",
    },
    "twoFactorCard.couldntLoadYourTwoFactor": {
      kind: "description",
      area: "Two factor card",
      text: "Couldn't load your two-factor settings.",
    },
    "twoFactorCard.signingInWillAskFor": {
      kind: "description",
      area: "Two factor card",
      text: "Signing in will ask for your password alone, and every other device will be signed out.",
    },
    "twoFactorCard.yourCurrentRecoveryCodesWill": {
      kind: "description",
      area: "Two factor card",
      text: "Your current recovery codes will stop working, including any you have left.",
    },
    "twoFactorChangeModal.couldNotReachUncavaCheck": {
      kind: "error",
      area: "Two factor change modal",
      text: "Could not reach Uncava. Check your connection and try again.",
    },
    "workspaceDateTimeCard.dateAndTimeSavedToast": {
      kind: "toast",
      area: "Workspace date time card",
      text: "Date and time saved",
    },
    "workspaceDateTimeCard.howDatesAndTimesRead": {
      kind: "description",
      area: "Workspace date time card",
      text: "How dates and times read in {workspaceName}. Each member's time zone follows their device unless they pick one in Settings → Profile; the formats are everyone's unless they choose their own.",
    },
    "workspaceDateTimeCard.fromUntilAMembersDevice": {
      kind: "help",
      area: "Workspace date time card",
      text: "From {suggestedFrom} · until a member's device is known",
    },
    "workspaceDateTimeCard.untilAMembersDeviceIs": {
      kind: "help",
      area: "Workspace date time card",
      text: "Until a member's device is known, and for workspace emails",
    },
    "workspaceDateTimeCard.noTimeZoneMatches": {
      kind: "description",
      area: "Workspace date time card",
      text: "No time zone matches",
    },
    "workspaceDateTimeCard.ofMembersFollowTheirDevice": {
      kind: "description",
      area: "Workspace date time card",
      text: "{membersAutomatic} of {memberCount} members follow their device · {pinned} chose a zone",
    },
    "workspaceDateTimeCard.everyMembersTimeZoneFollows": {
      kind: "description",
      area: "Workspace date time card",
      text: "Every member's time zone follows their device",
    },
    "workspaceDateTimeCard.aMembersTimeZoneAlso": {
      kind: "description",
      area: "Workspace date time card",
      text: "A member's time zone also sets when their sequences send and when their daily digest arrives.",
    },
    "workspaceExportCard.exportStartedWellEmailYouToast": {
      kind: "toast",
      area: "Workspace export card",
      text: "Export started — we'll email you when it's ready",
    },
    "workspaceExportCard.aZipOfEverythingIn": {
      kind: "description",
      area: "Workspace export card",
      text: "A zip of everything in {workspaceName}: positions, candidates, notes, documents and the audit log. It is built in the background, and we email you when it's ready.",
    },
    "workspaceExportCard.theExportStartedCouldNot": {
      kind: "description",
      area: "Workspace export card",
      text: "The export started {day} could not be built. Start it again.",
    },
    "workspaceExportCard.theLastExportExpiredOn": {
      kind: "description",
      area: "Workspace export card",
      text: "The last export expired on {day} and was deleted.",
    },
    "workspaceExportCard.startingAnExportAndEvery": {
      kind: "description",
      area: "Workspace export card",
      text: "Starting an export and every download are recorded in the audit log. Only admins can start one.",
    },
    "workspaceModeCard.workspaceTypeChangedToast": {
      kind: "toast",
      area: "Workspace mode card",
      text: "Workspace type changed",
    },
    "workspaceModeCard.whoYouHireForIt": {
      kind: "description",
      area: "Workspace mode card",
      text: "Who you hire for — it decides what your clients are called and how they are shown. Only admins can change it.",
    },
    "workspaceModeCard.thisChangesTheWorkspaceFor": {
      kind: "dialog",
      area: "Workspace mode card",
      text: "This changes the workspace for everyone in it, not just for you.",
    },
    "workspaceModeCard.everyColleagueAndClientContact": {
      kind: "dialog",
      area: "Workspace mode card",
      text: "Every colleague and client contact sees the new labels and screens on their next page load.",
    },
    "workspaceModeCard.clientsPositionsAndEverythingMapped": {
      kind: "dialog",
      area: "Workspace mode card",
      text: "Clients, positions and everything mapped for them are kept exactly as they are.",
    },
    "workspacePersonaCard.firmPersonaSavedToast": {
      kind: "toast",
      area: "Workspace persona card",
      text: "Firm persona saved",
    },
    "dataRetention.retentionIsOffCandidatesAre": {
      kind: "description",
      area: "Data retention",
      text: "Retention is off: candidates are kept until someone deletes them. You can still delete anyone from Candidates.",
    },
    "dataRetention.nobodyIsDeletedWithoutReview": {
      kind: "description",
      area: "Data retention",
      text: "Nobody is deleted without review. Whoever passes {period} waits under Due for deletion until an admin deletes them or keeps them for another {period}.",
    },
    "dataRetention.separatelyAnyoneNeverContactedAnd": {
      kind: "description",
      area: "Data retention",
      text: "Separately, anyone never contacted and with no consent is deleted automatically {period} after they were added — unless they're on a live position, restricted, or you chose Keep. This applies whatever you choose above.",
    },
    "dataRetention.retentionIsOffSoNobody": {
      kind: "description",
      area: "Data retention",
      text: "Retention is off, so nobody becomes due.",
    },
    "dataRetention.untouchedForAndInNo": {
      kind: "description",
      area: "Data retention",
      text: "Untouched for {period} and in no live position. Delete them, or keep them for another {period}.",
    },
    "dataRetention.retentionIsOffSoNobodyBecomes": {
      kind: "description",
      area: "Data retention",
      text: "Retention is off, so nobody becomes due. Choose a period above to start reviewing.",
    },
    "dataRetention.candidatesUntouchedForMonthsAnd": {
      kind: "description",
      area: "Data retention",
      text: "Candidates untouched for {savedMonths} months and in no live position appear here for you to review. Nothing is deleted until you say so.",
    },
    "dataRetention.retentionTurnedOff": { kind: "toast", area: "Data retention", text: "Retention turned off" },
    "dataRetention.candidatesAreNowKeptFor": {
      kind: "toast",
      area: "Data retention",
      text: "Candidates are now kept for {months} months untouched",
    },
    "dataRetention.thisEntryCameFromA": {
      kind: "description",
      area: "Data retention",
      text: "This entry came from a permanent deletion. Once it goes, anyone can add that person again — from the browser plugin, an import or by hand.",
    },
    "dataRetention.anyoneCanThenAddThis": {
      kind: "description",
      area: "Data retention",
      text: "Anyone can then add this person again — from the browser plugin, an import or by hand.",
    },
    "dataRetention.pasteALinkedinProfileLink": {
      kind: "error",
      area: "Data retention",
      text: "Paste a LinkedIn profile link, such as linkedin.com/in/name",
    },
    "integrationStatus.yourOwnAppNotSaved": {
      kind: "description",
      area: "Integration status",
      text: "Your own app, not saved yet",
    },
    "integrationStatus.notConnectedYetUncavasShared": {
      kind: "description",
      area: "Integration status",
      text: "Not connected yet. Uncava's shared app isn't available here, so use your own.",
    },
    "ownAppSchema.enterYourAppsApplicationClientId": {
      kind: "error",
      area: "Own app schema",
      text: "Enter your app's application (client) ID",
    },
    "ownAppSchema.enterYourAppsClientId": { kind: "error", area: "Own app schema", text: "Enter your app's client ID" },
    "ownAppSchema.thatClientIdIsToo": {
      kind: "error",
      area: "Own app schema",
      text: "That client ID is too long",
    },
    "ownAppSchema.thatDoesntLookLikeA": {
      kind: "error",
      area: "Own app schema",
      text: "That doesn't look like a client ID",
    },
    "ownAppSchema.aGoogleClientIdEnds": {
      kind: "error",
      area: "Own app schema",
      text: "A Google client ID ends in .apps.googleusercontent.com",
    },
    "ownAppSchema.anApplicationClientIdIs": {
      kind: "error",
      area: "Own app schema",
      text: "An application (client) ID is a GUID, as Overview shows it",
    },
    "ownAppSchema.enterYourDirectorysTenantId": {
      kind: "error",
      area: "Own app schema",
      text: "Enter your directory's tenant ID",
    },
    "ownAppSchema.useYourOwnDirectoryNot": {
      kind: "error",
      area: "Own app schema",
      text: "Use your own directory, not {tenantId}",
    },
    "ownAppSchema.thatTenantIdIsToo": {
      kind: "error",
      area: "Own app schema",
      text: "That tenant ID is too long",
    },
    "ownAppSchema.thatDoesntLookLikeATenant": {
      kind: "error",
      area: "Own app schema",
      text: "That doesn't look like a tenant ID or domain",
    },
    "ownAppSchema.enterYourAppsClientSecret": {
      kind: "error",
      area: "Own app schema",
      text: "Enter your app's client secret",
    },
    "ownAppSchema.thatSecretIsTooLong": {
      kind: "error",
      area: "Own app schema",
      text: "That secret is too long",
    },
    "ownAppSchema.aSecretHasNoSpaces": {
      kind: "error",
      area: "Own app schema",
      text: "A secret has no spaces. Check you copied the value alone",
    },
    "ownAppSchema.thatsTheSecretIdPaste": {
      kind: "error",
      area: "Own app schema",
      text: "That's the Secret ID. Paste the Value column instead",
    },
    "ownAppSchema.enterWhenTheSecretExpires": {
      kind: "error",
      area: "Own app schema",
      text: "Enter when the secret expires",
    },
    "ownAppSchema.thatDateHasPassed": { kind: "error", area: "Own app schema", text: "That date has passed" },
    "ownAppSchema.entraSecretsLastMonthsAt": {
      kind: "error",
      area: "Own app schema",
      text: "Entra secrets last 24 months at most. Check the date",
    },
    "profileSchema.enterYourFullName": { kind: "error", area: "Profile schema", text: "Enter your full name" },
    "profileSchema.thatNameIsTooLong": { kind: "error", area: "Profile schema", text: "That name is too long" },
    "profileSchema.thatTitleIsTooLong": { kind: "error", area: "Profile schema", text: "That title is too long" },
    "profileSchema.pickATimezoneFromThe": {
      kind: "error",
      area: "Profile schema",
      text: "Pick a timezone from the list",
    },
    "profileSchema.pickADateFormatFrom": {
      kind: "error",
      area: "Profile schema",
      text: "Pick a date format from the list",
    },
    "profileSchema.pickATimeFormatFrom": {
      kind: "error",
      area: "Profile schema",
      text: "Pick a time format from the list",
    },
    "profileSchema.pickALanguageFromThe": {
      kind: "error",
      area: "Profile schema",
      text: "Pick a language from the list",
    },
    "profileSchema.thatPhoneNumberIsToo": {
      kind: "error",
      area: "Profile schema",
      text: "That phone number is too long",
    },
    "profileSchema.enterAPhoneNumber": { kind: "error", area: "Profile schema", text: "Enter a phone number" },
    "profileSchema.thatAddressIsTooLong": { kind: "error", area: "Profile schema", text: "That address is too long" },
    "profileSchema.enterYourLinkedinProfileAddress": {
      kind: "error",
      area: "Profile schema",
      text: "Enter your LinkedIn profile address, like linkedin.com/in/your-name",
    },
    "weeklyHours.chooseAtLeastOneWorking": {
      kind: "error",
      area: "Weekly hours",
      text: "Choose at least one working day.",
    },
    "weeklyHours.aWorkingDayHasTo": {
      kind: "error",
      area: "Weekly hours",
      text: "A working day has to end after it starts.",
    },
    "pipelineStagesPage.stageAddedToEveryPositionToast": {
      kind: "toast",
      area: "Pipeline stages page",
      text: "Stage added to every position",
    },
    "pipelineStagesPage.stagesAreTheColumnsOf": {
      kind: "description",
      area: "Pipeline stages page",
      text: "Stages are the columns of a position's pipeline; every status belongs to one stage. A candidate holds a status, and moves between stages by changing it. A retired status stays on the candidates who hold it but is never offered again.",
    },
    "pipelineStagesPage.anAutomationIsPausedThe": {
      kind: "description",
      area: "Pipeline stages page",
      text: "An automation is paused: the status it moves people to was retired.",
    },
    "pipelineStagesPage.automationsArePausedTheStatuses": {
      kind: "description",
      area: "Pipeline stages page",
      text: "{pausedAutomations} automations are paused: the statuses they move people to were retired.",
    },
    "pipelineStagesPage.openAStageToSee": {
      kind: "description",
      area: "Pipeline stages page",
      text: "Open a stage to see its statuses.",
    },
    "pipelineStagesPage.aNewStageGoesIn": {
      kind: "description",
      area: "Pipeline stages page",
      text: "A new stage goes in last. A rename or a new colour reaches every position at once. Dropping a candidate on a stage's column gives them its default status, which is always in process. A status marked Out of process sends whoever holds it to the board's Out of process band, under its own stage, and nobody there is approached again.",
    },
    "settingsAiAppsPage.disconnectedToast": {
      kind: "toast",
      area: "Settings AI apps page",
      text: "{clientName} disconnected",
    },
    "settingsAiAppsPage.claudeChatgptAndOtherAi": {
      kind: "description",
      area: "Settings AI apps page",
      text: "Claude, ChatGPT and other AI apps that read Uncava over MCP. Each one asked you first, reads only what you ticked, and never changes anything.",
    },
    "settingsAiAppsPage.noAiAppsConnected": {
      kind: "empty-state",
      area: "Settings AI apps page",
      text: "No AI apps connected",
    },
    "settingsAiAppsPage.youHaventConnectedAnAi": {
      kind: "empty-state",
      area: "Settings AI apps page",
      text: "You haven't connected an AI app",
    },
    "settingsAiAppsPage.addTheMcpServerUrl": {
      kind: "description",
      area: "Settings AI apps page",
      text: "Add the MCP server URL above as a connector in Claude or ChatGPT. The app sends you here to sign in and choose what it may read; whatever you allow is listed on this page.",
    },
    "settingsAiAppsPage.addTheMcpServerUrlAbove": {
      kind: "description",
      area: "Settings AI apps page",
      text: "Add the MCP server URL above as a connector in your AI app. Your colleagues' connections are under All in {workspaceName}.",
    },
    "settingsAiAppsPage.anAiAppReadsOnly": {
      kind: "description",
      area: "Settings AI apps page",
      text: "An AI app reads only what its person can open today, in this workspace, and only what they ticked. It stops the moment they leave. As an admin you can see and disconnect every connection here.",
    },
    "settingsAiAppsPage.anAiAppReadsOnlyWhat": {
      kind: "description",
      area: "Settings AI apps page",
      text: "An AI app reads only what you can open today, in this workspace, and only what you ticked. It stops if you leave. An admin can see and disconnect every connection here.",
    },
    "settingsApiKeysPage.revokedToast": { kind: "toast", area: "Settings API keys page", text: "{name} revoked" },
    "settingsApiKeysPage.connectAnAtsABi": {
      kind: "description",
      area: "Settings API keys page",
      text: "Connect an ATS, a BI tool, a script or an AI agent to Uncava. A key reads positions, their companies and their executives — as JSON from the public API, or over MCP when it allows AI access. It changes data only when it holds a write scope and an admin allows changes through keys.",
    },
    "settingsApiKeysPage.noApiKeysYet": {
      kind: "empty-state",
      area: "Settings API keys page",
      text: "No API keys yet",
    },
    "settingsApiKeysPage.createAKeyForEach": {
      kind: "description",
      area: "Settings API keys page",
      text: "Create a key for each tool that reads from Uncava, so you can revoke one without breaking the others. A key reads positions, companies and executives, and changes them only when it holds a write scope.",
    },
    "settingsApiKeysPage.aPersonalKeyReadsOnly": {
      kind: "description",
      area: "Settings API keys page",
      text: "A personal key reads only the positions its owner can open, and stops working the moment they leave the workspace. A workspace key reads every position and outlives the person who made it; only an admin can make or revoke one.",
    },
    "settingsApiKeysPage.aKeyReadsOnlyThe": {
      kind: "description",
      area: "Settings API keys page",
      text: "A key reads only the positions you can open, and stops working if you leave the workspace. An admin can see and revoke every key here.",
    },
    "settingsAvailabilityPage.whenYourBookingLinkOffers": {
      kind: "description",
      area: "Settings availability page",
      text: "When your booking link offers times, and how much you send a day · {timeZone}",
    },
    "settingsAvailabilityPage.whenYourBookingLinkOffersTimes": {
      kind: "description",
      area: "Settings availability page",
      text: "When your booking link offers times, and how much you send a day",
    },
    "settingsAvailabilityPage.chooseALimitFromTo": {
      kind: "error",
      area: "Settings availability page",
      text: "Choose a limit from 1 to your workspace's {workspaceDailyEmailCap}.",
    },
    "settingsAvailabilityPage.availabilitySavedToast": {
      kind: "toast",
      area: "Settings availability page",
      text: "Availability saved",
    },
    "settingsAvailabilityPage.untilYouSetYourOwn": {
      kind: "description",
      area: "Settings availability page",
      text: "Until you set your own hours here, your booking link follows your Outlook working hours where Outlook states them, and the workspace's where it doesn't.",
    },
    "settingsAvailabilityPage.workspaceLimitADayYou": {
      kind: "description",
      area: "Settings availability page",
      text: "Workspace limit: {workspaceDailyEmailCap} a day. You can set a lower one, for a new mailbox warming up.",
    },
    "settingsCandidateTagsPage.tagAddedForTheWholeToast": {
      kind: "toast",
      area: "Settings candidate tags page",
      text: "Tag added for the whole team",
    },
    "settingsCandidateTagsPage.yourTeamsOwnLabelsOn": {
      kind: "description",
      area: "Settings candidate tags page",
      text: "Your team's own labels on candidates, shared by every position. Anyone on the team tags a person or creates a tag from the candidate drawer; an admin renames, recolours and retires them here.",
    },
    "settingsCandidateTagsPage.aRetiredTagStaysOn": {
      kind: "description",
      area: "Settings candidate tags page",
      text: "A retired tag stays on the people who have it and in their timeline, but can no longer be picked. A rename reaches every person at once, because a person holds the tag, not its spelling.",
    },
    "settingsCandidateTagsPage.renamedOnEveryPersonWhoToast": {
      kind: "toast",
      area: "Settings candidate tags page",
      text: "Renamed on every person who has it",
    },
    "settingsDataRetentionPage.whatTheAiMayWork": {
      kind: "description",
      area: "Settings data retention page",
      text: "What the AI may work out, what candidates are told, how long they are kept, and who must never be added again.",
    },
    "settingsDataRetentionPage.whatTheAiMayWorkOut": {
      kind: "description",
      area: "Settings data retention page",
      text: "What the AI may work out about the people you hold.",
    },
    "settingsGeneralPage.workspaceSettingsSavedToast": {
      kind: "toast",
      area: "Settings general page",
      text: "Workspace settings saved",
    },
    "settingsGeneralPage.workspaceIdentityAndDefaults": {
      kind: "description",
      area: "Settings general page",
      text: "Workspace identity and defaults",
    },
    "settingsGeneralPage.savingFillsThePersonasSectors": {
      kind: "description",
      area: "Settings general page",
      text: "Saving fills the persona's sectors and geographies from this company.",
    },
    "settingsGeneralPage.newPositionsExecutivesAndTemplates": {
      kind: "help",
      area: "Settings general page",
      text: "New positions, executives and templates start in this currency. Figures already recorded keep theirs.",
    },
    "settingsGeneralPage.everyMemberLosesAccessPending": {
      kind: "dialog",
      area: "Settings general page",
      text: "Every member loses access, pending invitations are cancelled, sequences stop and API keys and AI apps stop working.",
    },
    "settingsGeneralPage.everythingIsPermanentlyDeletedPositions": {
      kind: "dialog",
      area: "Settings general page",
      text: "Everything is permanently deleted: positions, candidates, notes, documents and recordings. A deletion certificate is then emailed to you.",
    },
    "settingsIntegrationsPage.howYourTeamsMailboxesCalendars": {
      kind: "description",
      area: "Settings integrations page",
      text: "How your team's mailboxes, calendars and video meetings connect. Uncava's shared apps need nothing from your IT department beyond an approval; your own apps keep every key inside your organisation.",
    },
    "settingsIntegrationsPage.uncavaIsApprovedForYourToast": {
      kind: "toast",
      area: "Settings integrations page",
      text: "Uncava is approved for your organisation",
    },
    "settingsIntegrationsPage.microsoftDidNotApproveUncava": {
      kind: "error",
      area: "Settings integrations page",
      text: "Microsoft did not approve Uncava for your organisation. Your IT department can try the link again.",
    },
    "settingsMeetingsPage.yourTeamsDefaultWorkingHours": {
      kind: "description",
      area: "Settings meetings page",
      text: "Your team's default working hours and sending limit. Each consultant can set their own.",
    },
    "settingsMeetingsPage.chooseALimitFromTo": {
      kind: "error",
      area: "Settings meetings page",
      text: "Choose a limit from 1 to {maxDailyEmailCap}.",
    },
    "settingsMeetingsPage.chooseFromToDays": {
      kind: "error",
      area: "Settings meetings page",
      text: "Choose from 0 to {maxApproachDays} days.",
    },
    "settingsMeetingsPage.meetingsEmailSavedToast": {
      kind: "toast",
      area: "Settings meetings page",
      text: "Meetings & email saved",
    },
    "settingsMeetingsPage.bookingLinksOfferTimesInside": {
      kind: "description",
      area: "Settings meetings page",
      text: "Booking links offer times inside these hours, in each consultant's own time zone. Calendars still decide who is free, and anyone using Outlook follows their Outlook working hours.",
    },
    "settingsMeetingsPage.theMostEachMailboxSends": {
      kind: "description",
      area: "Settings meetings page",
      text: "The most each mailbox sends through Uncava in a day. A consultant can set a lower one; anything over waits for the next day.",
    },
    "settingsMeetingsPage.beforeAnEmailOrA": {
      kind: "description",
      area: "Settings meetings page",
      text: "Before an email or a sequence, Uncava says who on your team has approached the person — by email, a call, LinkedIn or WhatsApp — and for which position. It warns; it never stops the send.",
    },
    "settingsNotificationsPage.savedToast": { kind: "toast", area: "Settings notifications page", text: "Saved" },
    "settingsNotificationsPage.whatReachesYouAndWhere": {
      kind: "description",
      area: "Settings notifications page",
      text: "What reaches you, and where",
    },
    "settingsNotificationsPage.everyWeekdayAt": {
      kind: "description",
      area: "Settings notifications page",
      text: "Every weekday at 08:00 ({timeZone})",
    },
    "settingsNotificationsPage.savedForTheWholeWorkspaceToast": {
      kind: "toast",
      area: "Settings notifications page",
      text: "Saved for the whole workspace",
    },
    "settingsNotificationsPage.whenOutreachNeedsAPerson": {
      kind: "description",
      area: "Settings notifications page",
      text: "When outreach needs a person, Uncava files a task for whoever started the sequence.",
    },
    "settingsProfilePage.profilePhotoSavedToast": {
      kind: "toast",
      area: "Settings profile page",
      text: "Profile photo saved",
    },
    "settingsProfilePage.profilePhotoRemovedToast": {
      kind: "toast",
      area: "Settings profile page",
      text: "Profile photo removed",
    },
    "settingsProfilePage.profileSavedToast": { kind: "toast", area: "Settings profile page", text: "Profile saved" },
    "settingsProfilePage.couldNotRemoveYourPhotoToast": {
      kind: "toast",
      area: "Settings profile page",
      text: "Could not remove your photo. Try again.",
    },
    "settingsProfilePage.howYouAppearAcrossThe": {
      kind: "description",
      area: "Settings profile page",
      text: "How you appear across the workspace",
    },
    "settingsSecurityPage.sessionSignedOutToast": {
      kind: "toast",
      area: "Settings security page",
      text: "Session signed out",
    },
    "settingsSecurityPage.otherSessionSignedOutToast": {
      kind: "toast",
      area: "Settings security page",
      text: "1 other session signed out",
    },
    "settingsSecurityPage.otherSessionsSignedOutToast": {
      kind: "toast",
      area: "Settings security page",
      text: "{revoked} other sessions signed out",
    },
    "settingsSecurityPage.passwordUpdatedToast": {
      kind: "toast",
      area: "Settings security page",
      text: "Password updated",
    },
    "settingsSecurityPage.passwordTwoFactorAuthenticationSessions": {
      kind: "description",
      area: "Settings security page",
      text: "Password, two-factor authentication, sessions and the workspace's audit log",
    },
    "settingsSecurityPage.passwordTwoFactorAuthenticationAnd": {
      kind: "description",
      area: "Settings security page",
      text: "Password, two-factor authentication and sessions",
    },
    "settingsTaskPresetsPage.presetAddedForTheWholeToast": {
      kind: "toast",
      area: "Settings task presets page",
      text: "Preset added for the whole team",
    },
    "settingsTaskPresetsPage.retiredTasksThatUseItToast": {
      kind: "toast",
      area: "Settings task presets page",
      text: "Retired — tasks that use it keep it",
    },
    "settingsTaskPresetsPage.presetOfferedAgainToast": {
      kind: "toast",
      area: "Settings task presets page",
      text: "Preset offered again",
    },
    "settingsTaskPresetsPage.presetSavedToast": {
      kind: "toast",
      area: "Settings task presets page",
      text: "Preset saved",
    },
    "settingsTaskPresetsPage.presetsYourTeamPicksFrom": {
      kind: "description",
      area: "Settings task presets page",
      text: "Presets your team picks from when setting a next action. Anyone can still type their own.",
    },
    "settingsTaskPresetsPage.noPresetsAreOfferedAdd": {
      kind: "description",
      area: "Settings task presets page",
      text: "No presets are offered. Add one, or restore a retired one.",
    },
    "settingsTaskPresetsPage.aRetiredPresetStaysOn": {
      kind: "description",
      area: "Settings task presets page",
      text: "A retired preset stays on the tasks that already use it, but is no longer offered. Changing a preset never changes a task already set from it.",
    },
    "settingsTaskPresetsPage.titlesYourTeamTypedBy": {
      kind: "description",
      area: "Settings task presets page",
      text: "Titles your team typed by hand in the last 90 days.",
    },
    "noticeVersionsBlock.onePersonWasLastToldUnderAnOlder": {
      kind: "description",
      area: "Notice versions block",
      text: "1 person was last told under an older version, or before the first. Find them in Candidates → Show → On an older notice.",
    },
    "noticeVersionsBlock.peopleWereLastToldUnderAnOlder": {
      kind: "description",
      area: "Notice versions block",
      text: "{older} people were last told under an older version, or before the first. Find them in Candidates → Show → On an older notice.",
    },
    "pipelineStageCard.andItsStatusesRetiredToast": {
      kind: "toast",
      area: "Pipeline stage card",
      text: "{label} and its statuses retired",
    },
    "integrationConnections.accountsConnectedThroughThisApp": {
      kind: "description",
      area: "Integration connections",
      text: "{accounts} connected through this app.",
    },
    "integrationConnections.oneAccountIsConnectedThroughYourApp": {
      kind: "dialog",
      area: "Integration connections",
      text: "{accounts} is connected through your app.",
    },
    "integrationConnections.accountsAreConnectedThroughYourApp": {
      kind: "dialog",
      area: "Integration connections",
      text: "{accounts} are connected through your app.",
    },
    "integrationCard.usesTheSharedAppOneAccountAskedToast": {
      kind: "toast",
      area: "Integration card",
      text: "{title} uses the shared app. {accounts} was asked to connect again",
    },
    "integrationCard.usesTheSharedAppAccountsAskedToast": {
      kind: "toast",
      area: "Integration card",
      text: "{title} uses the shared app. {accounts} were asked to connect again",
    },
  },
);
