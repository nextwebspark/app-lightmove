import { defineWording } from "../../lib/wording/wording";

/** The Outreach screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const outreachWording = defineWording(
  "outreach",
  { page: "Outreach" },
  {
    "pendingContactTray.loggedAsWrongNumber": {
      kind: "description",
      area: "Pending contact tray",
      text: "Logged as Wrong number.",
    },
    "useLogPendingContact.wrongNumberToast": {
      kind: "toast",
      area: "Use log pending contact",
      text: "{loggedToast} · Wrong number",
    },
    "bookCallDialog.callWithMovedToTheyveToast": {
      kind: "toast",
      area: "Book call dialog",
      text: "Call with {firstName} moved to {when}. They've been sent the new time.",
    },
    "bookCallDialog.inviteSentToForToast": {
      kind: "toast",
      area: "Book call dialog",
      text: "Invite sent to {firstName} for {when}.",
    },
    "bookCallDialog.addAnEmailForTo": {
      kind: "error",
      area: "Book call dialog",
      text: "Add an email for {firstName} to send an invite",
    },
    "bookCallDialog.giveTheCallATitle": {
      kind: "error",
      area: "Book call dialog",
      text: "Give the call a title",
    },
    "bookCallDialog.outsideYourWorkingHours": {
      kind: "description",
      area: "Book call dialog",
      text: "Outside your working hours",
    },
    "bookCallDialog.freeOnYourCalendar": {
      kind: "description",
      area: "Book call dialog",
      text: "Free on your calendar",
    },
    "bookCallDialog.dragToPickATime": {
      kind: "dialog",
      area: "Book call dialog",
      text: "Drag to pick a time · click for {lengthLabel}",
    },
    "bookCallDialog.seesTheTitleKeepThe": {
      kind: "dialog",
      area: "Book call dialog",
      text: "{firstName} sees the title. Keep the business unit out of it.",
    },
    "bookCallDialog.whereYourOrganisationDoesntOffer": {
      kind: "dialog",
      area: "Book call dialog",
      text: "Where your organisation doesn't offer Teams, the invite goes without a link.",
    },
    "callAssistantPanel.questionsForThisCallFrom": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Questions for this call from the brief, and for what {firstName}'s record is missing.",
    },
    "callAssistantPanel.recordsTheCallAndFiles": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Records the call and files the notes on {firstName}'s record. Ask {firstName} first.",
    },
    "callAssistantPanel.theLastAttemptDidntWork": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "The last attempt didn't work: {failureWords}. You can send it again.",
    },
    "callAssistantPanel.joinsAMinuteBefore": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Joins a minute before {timeOfDay}.",
    },
    "callAssistantPanel.onlyWhoeverSentTheNotetaker": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Only whoever sent the Notetaker can change it.",
    },
    "callAssistantPanel.coverageAndGapsForYou": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Coverage and gaps, for you only, during the call.",
    },
    "callAssistantPanel.callStartedEarlySendThe": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Call started early? Send the Notetaker now.",
    },
    "callAssistantPanel.onItsWayIntoThe": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "On its way into the call. Let it in if it waits in the lobby.",
    },
    "callAssistantPanel.leavingTheCallTheNotes": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "Leaving the call. The notes follow in a minute or two.",
    },
    "callAssistantPanel.thisCallIsBookedFor": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "This call is booked for {meetingWhen}. The Notetaker joins the meeting link now, and records whoever is there.",
    },
    "callAssistantPanel.theNotetakerLeavesTheCall": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "The Notetaker leaves the call now and writes up what it heard. It can't rejoin this call.",
    },
    "callAssistantPanel.theNotetakerLeavesTheCallAnd": {
      kind: "dialog",
      area: "Call assistant panel",
      text: "The Notetaker leaves the call, and nothing it recorded is kept or filed. To keep the notes, use End & file notes.",
    },
    "callAssistantPanel.liveCopilotIsOffFor": {
      kind: "description",
      area: "Call assistant panel",
      text: "Live copilot is off for this call. It is chosen before it is sent.",
    },
    "callChangesDialog.oneChangeSavedToRecordToast": {
      kind: "toast",
      area: "Call changes dialog",
      text: "1 change saved to {firstName}'s record",
    },
    "callChangesDialog.changesSavedToRecordToast": {
      kind: "toast",
      area: "Call changes dialog",
      text: "{count} changes saved to {firstName}'s record",
    },
    "callChangesDialog.couldntReadTheTranscriptJust": {
      kind: "dialog",
      area: "Call changes dialog",
      text: "Couldn't read the transcript just now.",
    },
    "callChangesDialog.theCallDidntStateAnything": {
      kind: "dialog",
      area: "Call changes dialog",
      text: "The call didn't state anything new for {firstName}'s record.",
    },
    "callChangesDialog.toChangeAnyOfIt": {
      kind: "dialog",
      area: "Call changes dialog",
      text: "To change any of it, edit {firstName}'s record.",
    },
    "callChangesDialog.nothingIsSavedUntilYou": {
      kind: "description",
      area: "Call changes dialog",
      text: "Nothing is saved until you apply.",
    },
    "candidateDetailsPane.notInASequence": {
      kind: "description",
      area: "Candidate details pane",
      text: "Not in a sequence.",
    },
    "candidateDetailsPane.stepDue": {
      kind: "description",
      area: "Candidate details pane",
      text: "Step {step} due {sendTime}.",
    },
    "candidateDetailsPane.waitingForItsSendingHours": {
      kind: "description",
      area: "Candidate details pane",
      text: "Waiting for its sending hours.",
    },
    "candidateDetailsPane.noSendsScheduled": {
      kind: "description",
      area: "Candidate details pane",
      text: "{label} · {note}. No sends scheduled.",
    },
    "candidateDetailsPane.labelNoSendsScheduled": {
      kind: "description",
      area: "Candidate details pane",
      text: "{label}. No sends scheduled.",
    },
    "composerAttachments.theirDocumentsCouldntBeRead": {
      kind: "description",
      area: "Composer attachments",
      text: "Their documents couldn’t be read just now.",
    },
    "composerAttachments.noDocumentsOnFileFor": {
      kind: "empty-state",
      area: "Composer attachments",
      text: "No documents on file for them yet.",
    },
    "connectFirstButton.reconnectYourMailboxFirst": {
      kind: "description",
      area: "Connect first button",
      text: "Reconnect your mailbox first",
    },
    "connectFirstButton.connectYourMailboxFirst": {
      kind: "description",
      area: "Connect first button",
      text: "Connect your mailbox first",
    },
    "connectFirstButton.emailsGoFromYourOwn": {
      kind: "description",
      area: "Connect first button",
      text: "Emails go from your own address, and replies come back here.",
    },
    "conversationEventCard.theRecipientsServerRejectedThe": {
      kind: "description",
      area: "Conversation event card",
      text: "The recipient’s server rejected the message.",
    },
    "conversationEventCard.whatTheyWroteIsntKept": {
      kind: "description",
      area: "Conversation event card",
      text: "What they wrote isn’t kept for this mailbox.",
    },
    "conversationEventCard.scheduledEmailCancelledToast": {
      kind: "toast",
      area: "Conversation event card",
      text: "Scheduled email cancelled.",
    },
    "conversationListPane.onlyTheFirstAreListed": {
      kind: "description",
      area: "Conversation list pane",
      text: "Only the first 500 are listed. Search to narrow them.",
    },
    "conversationListPane.noMatches": { kind: "description", area: "Conversation list pane", text: "No matches." },
    "conversationListPane.noConversationsYet": {
      kind: "empty-state",
      area: "Conversation list pane",
      text: "No conversations yet.",
    },
    "conversationListPane.nothingToDo": { kind: "description", area: "Conversation list pane", text: "Nothing to do." },
    "conversationListPane.nothingScheduled": {
      kind: "description",
      area: "Conversation list pane",
      text: "Nothing scheduled.",
    },
    "conversationListPane.nothingSentYet": {
      kind: "description",
      area: "Conversation list pane",
      text: "Nothing sent yet.",
    },
    "conversationPane.nothingYetWithOnThis": {
      kind: "description",
      area: "Conversation pane",
      text: "Nothing yet with {firstName} on this position. Write the first email below, or add them to a sequence.",
    },
    "directBookingForm.minTimesIn": {
      kind: "description",
      area: "Direct booking form",
      text: "{minutes} min · times in {timeZone}",
    },
    "directBookingForm.noFreeTimeOnPick": {
      kind: "description",
      area: "Direct booking form",
      text: "No free time on {slotDayLabel}. Pick another day, or page ahead.",
    },
    "directBookingForm.theInviteGoesHere": { kind: "help", area: "Direct booking form", text: "The invite goes here." },
    "directBookingForm.thisBookingLinkIsNo": {
      kind: "description",
      area: "Direct booking form",
      text: "This booking link is no longer available.",
    },
    "directBookingForm.tooManyTriesJustNow": {
      kind: "description",
      area: "Direct booking form",
      text: "Too many tries just now. Wait a few minutes, then reload.",
    },
    "directBookingForm.theCalendarCouldntBeRead": {
      kind: "description",
      area: "Direct booking form",
      text: "The calendar couldn't be read just now. Try again in a moment.",
    },
    "directBookingForm.thatTimeWasJustTaken": {
      kind: "error",
      area: "Direct booking form",
      text: "That time was just taken. Pick another.",
    },
    "directBookingForm.tooManyBookingsFromHere": {
      kind: "description",
      area: "Direct booking form",
      text: "Too many bookings from here just now. Try again later.",
    },
    "directBookingForm.thatCouldntBeBookedCheck": {
      kind: "error",
      area: "Direct booking form",
      text: "That couldn't be booked. Check your email address and try again.",
    },
    "drawerOutreachTimeline.tickSeveralToCombineOr": {
      kind: "description",
      area: "Drawer outreach timeline",
      text: "Tick several to combine, or choose Only. Nothing ticked shows everything.",
    },
    "drawerOutreachTimeline.olderHistoryIsInThe": {
      kind: "description",
      area: "Drawer outreach timeline",
      text: "Older history is in the Activity tab.",
    },
    "drawerOutreachTimeline.nothingOfThisKindYet": {
      kind: "empty-state",
      area: "Drawer outreach timeline",
      text: "Nothing of this kind yet",
    },
    "drawerOutreachTimeline.noContactWithYet": {
      kind: "empty-state",
      area: "Drawer outreach timeline",
      text: "No contact with {firstName} yet",
    },
    "drawerOutreachTimeline.emailsYouSendRepliesThe": {
      kind: "description",
      area: "Drawer outreach timeline",
      text: "Emails you send, replies, the calls, LinkedIn and WhatsApp messages and meetings you log, and recorded calls with their notes all land here, newest first.",
    },
    "enrolDialog.addAtMostPeopleAt": {
      kind: "error",
      area: "Enrol dialog",
      text: "Add at most {maxPeoplePerStart} people at a time — untick {overBy}",
    },
    "enrolDialog.toAddSkipped": {
      kind: "description",
      area: "Enrol dialog",
      text: "{chosenCount} to add · {skippedCount} skipped",
    },
    "enrolDialog.reviewingOfEditsAreKept": {
      kind: "description",
      area: "Enrol dialog",
      text: "Reviewing {position} of {chosenCount}. Edits are kept for this person only.",
    },
    "enrolDialog.nothingIsSentUntilYou": {
      kind: "description",
      area: "Enrol dialog",
      text: "Nothing is sent until you press Start.",
    },
    "enrolDialog.openerRedraftedToast": { kind: "toast", area: "Enrol dialog", text: "Opener redrafted." },
    "enrolDialog.noCompanyOnFile": { kind: "description", area: "Enrol dialog", text: "No company on file" },
    "enrolDialog.nobodyIsMappedHereYet": {
      kind: "description",
      area: "Enrol dialog",
      text: "Nobody is mapped here yet.",
    },
    "enrolDialog.thisSequencesFirstEmailHas": {
      kind: "description",
      area: "Enrol dialog",
      text: "This sequence's first email has no opener.",
    },
    "enrolDialog.yourSignaturesCouldNotBe": {
      kind: "description",
      area: "Enrol dialog",
      text: "Your signatures could not be read, so every email of this sequence goes without one.",
    },
    "enrolDialog.onEveryEmailOfThe": {
      kind: "description",
      area: "Enrol dialog",
      text: "on every email of the sequence",
    },
    "enrolDialog.eachOnlyIfHasntReplied": {
      kind: "description",
      area: "Enrol dialog",
      text: "{followUpLine}, each only if {firstName} hasn't replied.",
    },
    "enrolDialog.theFirstGoesAtOnce": {
      kind: "description",
      area: "Enrol dialog",
      text: "The first goes at once and the rest a few minutes apart, whatever the hour",
    },
    "enrolDialog.itGoesAtOnceWhatever": {
      kind: "description",
      area: "Enrol dialog",
      text: "It goes at once, whatever the hour",
    },
    "enrolDialog.upToDaysAheadTime": {
      kind: "description",
      area: "Enrol dialog",
      text: "Up to {startHorizonDays} days ahead, {city} time",
    },
    "enrolDialog.thatIsOutsideThisSequences": {
      kind: "description",
      area: "Enrol dialog",
      text: "That is outside this sequence's sending schedule ({scheduleLabel}). The first emails still go then; follow-ups keep to the schedule.",
    },
    "enrolDialog.followuplineForAnyoneWhoHasntReplied": {
      kind: "description",
      area: "Enrol dialog",
      text: "{followUpLine}, for anyone who hasn't replied",
    },
    "enrolDialog.anyoneStillIdentifiedMovesTo": {
      kind: "description",
      area: "Enrol dialog",
      text: "Anyone still Identified moves to Contacted when their first email goes",
    },
    "enrolDialog.chooseADayAndA": { kind: "error", area: "Enrol dialog", text: "Choose a day and a time." },
    "enrolDialog.chooseATimeThatIs": {
      kind: "error",
      area: "Enrol dialog",
      text: "Choose a time that is still ahead.",
    },
    "enrolDialog.chooseATimeWithinThe": {
      kind: "error",
      area: "Enrol dialog",
      text: "Choose a time within the next {startHorizonDays} days.",
    },
    "enrolDialog.startedGoingOutNow": {
      kind: "description",
      area: "Enrol dialog",
      text: "Started. {enrolled} {emails} going out now.",
    },
    "enrolDialog.startedFromTime": {
      kind: "description",
      area: "Enrol dialog",
      text: "Started. {enrolled} {emails} from {when} {zoneCity} time.",
    },
    "enrolDialog.isIncludedSomeoneOnYour": {
      kind: "description",
      area: "Enrol dialog",
      text: "{fullName} is included: someone on your team approached them recently",
    },
    "enrolDialog.isLeftOutSomeoneOn": {
      kind: "description",
      area: "Enrol dialog",
      text: "{fullName} is left out: someone on your team approached them recently. Tick their row on Choose to include them",
    },
    "mailboxSetupCard.sendFromYourOwnEmail": {
      kind: "empty-state",
      area: "Mailbox setup card",
      text: "Send from your own email. Replies show up here.",
    },
    "mailboxSetupCard.uncavaOnlyReadsThreadsIt": {
      kind: "empty-state",
      area: "Mailbox setup card",
      text: "Uncava only reads threads it starts, and only keeps meetings with people you’ve mapped.",
    },
    "meetingsSection.callWithCancelledTheyveBeenToast": {
      kind: "toast",
      area: "Meetings section",
      text: "Call with {firstName} cancelled. They've been told.",
    },
    "meetingsSection.comesOffYourCalendarAnd": {
      kind: "dialog",
      area: "Meetings section",
      text: "{meetingWhen} comes off your calendar, and {firstName} is told the call is cancelled. Their status stays where it is.",
    },
    "meetingsSection.meetingsCouldntBeLoaded": {
      kind: "description",
      area: "Meetings section",
      text: "Meetings couldn’t be loaded.",
    },
    "meetingsSection.meetingsCouldntBeLoaded2": {
      kind: "description",
      area: "Meetings section",
      text: "Meetings couldn't be loaded.",
    },
    "meetingsSection.noMeetingsWithOnYour": {
      kind: "empty-state",
      area: "Meetings section",
      text: "No meetings with {firstName} on your team's calendars yet.",
    },
    "meetingsSection.fromYourTeamsConnectedCalendars": {
      kind: "description",
      area: "Meetings section",
      text: "From your team's connected calendars. Only meetings with {firstName}'s addresses are kept, never the rest of anyone's calendar.",
    },
    "newEmailButton.noOneOnThisPosition": {
      kind: "description",
      area: "New email button",
      text: "No one on this position matches.",
    },
    "newEmailButton.nobodyOnThisPositionYet": {
      kind: "description",
      area: "New email button",
      text: "Nobody on this position yet.",
    },
    "newEmailButton.moreKeepTypingToNarrow": {
      kind: "description",
      area: "New email button",
      text: "{moreCount} more. Keep typing to narrow.",
    },
    "newEmailButton.typeToFindAnyoneOf": {
      kind: "description",
      area: "New email button",
      text: "Type to find anyone of the {everyoneCount} on this position.",
    },
    "outreachSection.recordWhereTheyStand": {
      kind: "description",
      area: "Outreach section",
      text: "Record where they stand.",
    },
    "outreachSection.followUpInTheSame": {
      kind: "description",
      area: "Outreach section",
      text: "Follow-up in the same thread",
    },
    "outreachSection.theirSequenceStopped": {
      kind: "description",
      area: "Outreach section",
      text: "Their sequence stopped.",
    },
    "outreachSection.notSent": { kind: "description", area: "Outreach section", text: "{unsentPhrase} not sent." },
    "outreachSection.bookedACallThroughYour": {
      kind: "description",
      area: "Outreach section",
      text: "{firstName} booked a call through your link",
    },
    "outreachSection.aCallWasBookedWith": {
      kind: "description",
      area: "Outreach section",
      text: "A call was booked with {firstName}",
    },
    "outreachSection.theAddressBounced": {
      kind: "description",
      area: "Outreach section",
      text: "The address bounced.",
    },
    "peopleInOutreach.nobodyHere": { kind: "description", area: "People in outreach", text: "Nobody here." },
    "peopleInOutreach.ofPeopleReached": {
      kind: "description",
      area: "People in outreach",
      text: "{replyShare}% of people reached",
    },
    "peopleInOutreach.someoneNoLongerOnThis": {
      kind: "description",
      area: "People in outreach",
      text: "Someone no longer on this position",
    },
    "privacyFooterPreview.stopEmailsFromUs": {
      kind: "description",
      area: "Privacy footer preview",
      text: "Stop emails from us",
    },
    "replyComposer.scheduledForToast": { kind: "toast", area: "Reply composer", text: "Scheduled for {whenLabel}." },
    "replyComposer.goesToWithinAMinuteToast": {
      kind: "toast",
      area: "Reply composer",
      text: "Goes to {firstName} within a minute.",
    },
    "replyComposer.everyStepOfThisSequenceToast": {
      kind: "toast",
      area: "Reply composer",
      text: "Every step of this sequence has gone.",
    },
    "replyComposer.tooLongToSendShorten": {
      kind: "description",
      area: "Reply composer",
      text: "Too long to send. Shorten it to {bodyMaxLength} characters.",
    },
    "replyComposer.hasNothingOnFileFor": {
      kind: "error",
      area: "Reply composer",
      text: "{labels} has nothing on file for {firstName}: click it to type one for this email, or remove it.",
    },
    "replyComposer.variablesHaveNothingOnFile": {
      kind: "error",
      area: "Reply composer",
      text: "{blanksCount} variables have nothing on file for {firstName}: {labels}. Click one to type it for this email, or remove it.",
    },
    "replyComposer.fillInOrRemoveOneVariable": {
      kind: "error",
      area: "Reply composer",
      text: "Fill in or remove 1 variable to send: {problems}.",
    },
    "replyComposer.fillInOrRemoveVariables": {
      kind: "error",
      area: "Reply composer",
      text: "Fill in or remove {count} variables to send: {problems}.",
    },
    "replyComposer.chooseADayAndA": { kind: "error", area: "Reply composer", text: "Choose a day and a time" },
    "replyComposer.pickATimeStillAhead": {
      kind: "error",
      area: "Reply composer",
      text: "Pick a time still ahead",
    },
    "replyComposer.pickATimeWithinThe": {
      kind: "error",
      area: "Reply composer",
      text: "Pick a time within the next 60 days",
    },
    "replyComposer.connectYourMailboxToWrite": {
      kind: "description",
      area: "Reply composer",
      text: "Connect your mailbox to write from here. Emails go from your own address.",
    },
    "replyComposer.yourMailboxNeedsReconnectingBefore": {
      kind: "description",
      area: "Reply composer",
      text: "Your mailbox needs reconnecting before anything more can go from it.",
    },
    "replyComposer.outreachEmailIsntSwitchedOn": {
      kind: "description",
      area: "Reply composer",
      text: "Outreach email isn't switched on for your workspace.",
    },
    "replyComposer.yourMailboxCouldntBeRead": {
      kind: "description",
      area: "Reply composer",
      text: "Your mailbox couldn't be read just now.",
    },
    "replyComposer.thisPositionIsArchivedRestore": {
      kind: "description",
      area: "Reply composer",
      text: "This position is archived. Restore it to write from here.",
    },
    "replyComposer.isMarkedDoNotContact": {
      kind: "description",
      area: "Reply composer",
      text: "{firstName} is marked do not contact.",
    },
    "replyComposer.noEmailAddressOnFile": {
      kind: "description",
      area: "Reply composer",
      text: "No email address on file for {firstName}. Add one in the candidate record.",
    },
    "sequenceCards.writeOneThenAddPeople": {
      kind: "empty-state",
      area: "Sequence cards",
      text: "Write one, then add people to it from In universe, Shortlisted or a conversation.",
    },
    "sequenceCards.writeOneThenAddPeopleTo": {
      kind: "empty-state",
      area: "Sequence cards",
      text: "Write one, then add people to it from In universe or a conversation.",
    },
    "stopRunDialog.remainingEmailsWontBeSent": {
      kind: "dialog",
      area: "Stop run dialog",
      text: "Remaining emails won't be sent. This can't be resumed.",
    },
    "transcriptSheet.theTranscriptCouldntBeLoaded": {
      kind: "dialog",
      area: "Transcript sheet",
      text: "The transcript couldn't be loaded.",
    },
    "transcriptSheet.nothingWasHeardOnThis": {
      kind: "dialog",
      area: "Transcript sheet",
      text: "Nothing was heard on this call.",
    },
    "transcriptSheet.noLineMatches": { kind: "dialog", area: "Transcript sheet", text: "No line matches." },
    "transcriptSheet.onlyYourTeamCanRead": {
      kind: "dialog",
      area: "Transcript sheet",
      text: "Only your team can read this. Speakers are named as they joined the call.",
    },
    "variableChipPopover.nothingOnFileForType": {
      kind: "description",
      area: "Variable chip popover",
      text: "Nothing on file for {forWhom}. Type it for this email, or remove it.",
    },
    "variableChipPopover.nothingOnFileForThe": {
      kind: "description",
      area: "Variable chip popover",
      text: "Nothing on file for {forWhom}: the fallback stands in.",
    },
    "variableChipPopover.madeForYouWhenIt": {
      kind: "description",
      area: "Variable chip popover",
      text: "Made for you when it is sent.",
    },
    "variableChipPopover.saveAsTemplateKeepsIt": {
      kind: "description",
      area: "Variable chip popover",
      text: "Save as template keeps it a variable, so it fills in for whoever you write to next.",
    },
    "variableMenu.noVariableMatches": {
      kind: "description",
      area: "Variable menu",
      text: "No variable matches “{query}”.",
    },
    "zoomConnectControl.zoomDisconnectedToast": {
      kind: "toast",
      area: "Zoom connect control",
      text: "Zoom disconnected.",
    },
    "zoomConnectControl.zoomConnectedToast": { kind: "toast", area: "Zoom connect control", text: "Zoom connected." },
    "zoomConnectControl.zoomNeedsReconnecting": {
      kind: "description",
      area: "Zoom connect control",
      text: "Zoom needs reconnecting.",
    },
    "suggestionRow.cantBeAppliedAnyMore": {
      kind: "description",
      area: "Suggestion row",
      text: "Can't be applied any more: the Open to relocate tag was renamed or retired.",
    },
    "suggestionRow.cantBeAppliedAnyMoreThe": {
      kind: "description",
      area: "Suggestion row",
      text: "Can't be applied any more: the package on file is in another currency. Edit it on the Compensation section.",
    },
    "copilotPanel.stopsTheLiveReadingFor": {
      kind: "help",
      area: "Copilot panel",
      text: "Stops the live reading for everyone. The recording continues.",
    },
    "copilotPanel.theTranscriptAppearsHereAs": {
      kind: "empty-state",
      area: "Copilot panel",
      text: "The transcript appears here as people speak.",
    },
    "copilotPanel.theLiveReadingStopsFor": {
      kind: "description",
      area: "Copilot panel",
      text: "The live reading stops for everyone watching. Coverage stays as it is now. The Notetaker keeps recording and the notes are still filed after the call.",
    },
    "copilotPanel.waitingForTheNotetakerTo": {
      kind: "description",
      area: "Copilot panel",
      text: "Waiting for the Notetaker to be let into the call. Coverage below starts from what is on file.",
    },
    "copilotPanel.theBriefHasNoCompetencies": {
      kind: "description",
      area: "Copilot panel",
      text: "The brief has no competencies yet.",
    },
    "copilotPanel.nobodyHasSpokenYet": { kind: "empty-state", area: "Copilot panel", text: "Nobody has spoken yet." },
    "copilotPanel.noQuestionsWerePreparedFor": {
      kind: "description",
      area: "Copilot panel",
      text: "No questions were prepared for this call. Prepare questions from the call's row before the next one.",
    },
    "copilotPanel.callEnded": { kind: "description", area: "Copilot panel", text: "Call ended." },
    "copilotPanel.notesOnTheWay": { kind: "description", area: "Copilot panel", text: "Notes on the way." },
    "copilotPanel.notesAreFiledFromThe": {
      kind: "description",
      area: "Copilot panel",
      text: "Notes are filed from the recording.",
    },
    "copilotPanel.notCovered": { kind: "description", area: "Copilot panel", text: "Not covered: {open}" },
    "copilotPanel.everythingWasCovered": {
      kind: "description",
      area: "Copilot panel",
      text: "Everything was covered.",
    },
    "copilotPanel.notetakerLeftNothingRecorded": {
      kind: "description",
      area: "Copilot panel",
      text: "Notetaker left · nothing recorded",
    },
    "copilotPanel.callEndedNotesFiled": {
      kind: "description",
      area: "Copilot panel",
      text: "Call ended · notes filed",
    },
    "copilotPanel.callEndedNotesOnThe": {
      kind: "description",
      area: "Copilot panel",
      text: "Call ended · notes on the way",
    },
    "copilotPanel.copilotStoppedRecordingContinues": {
      kind: "description",
      area: "Copilot panel",
      text: "Copilot stopped · recording continues",
    },
    "copilotPanel.waitingToBeLetIn": { kind: "description", area: "Copilot panel", text: "Waiting to be let in…" },
    "copilotTab.yourBrowserBlockedTheWindowToast": {
      kind: "toast",
      area: "Copilot tab",
      text: "Your browser blocked the window. Allow pop-ups for Uncava and try again.",
    },
    "copilotTab.itStaysOnTopOf": {
      kind: "description",
      area: "Copilot tab",
      text: "It stays on top of your call. Show it here to keep it beside {firstName}'s record.",
    },
    "interviewPlanDialog.questionsForSavedToast": {
      kind: "toast",
      area: "Interview plan dialog",
      text: "Questions for {firstName} saved.",
    },
    "interviewPlanDialog.questionsCopiedToast": {
      kind: "toast",
      area: "Interview plan dialog",
      text: "Questions copied.",
    },
    "interviewPlanDialog.couldntCopyTheQuestionsToast": {
      kind: "toast",
      area: "Interview plan dialog",
      text: "Couldn't copy the questions.",
    },
    "interviewPlanDialog.couldntPrepareTheQuestionsJust": {
      kind: "dialog",
      area: "Interview plan dialog",
      text: "Couldn't prepare the questions just now.",
    },
    "interviewPlanDialog.theQuestionsYouTickedReworded": {
      kind: "dialog",
      area: "Interview plan dialog",
      text: "The questions you ticked, reworded or added since the last save are lost.",
    },
    "interviewPlanDialog.checkingSRecordForGaps": {
      kind: "description",
      area: "Interview plan dialog",
      text: "Checking {firstName}'s record for gaps",
    },
    "interviewPlanDialog.preparingQuestionsForThisTakes": {
      kind: "description",
      area: "Interview plan dialog",
      text: "Preparing questions for {firstName}. This takes a few seconds.",
    },
    "interviewPlanDialog.howMatchesTheBriefCompetencies": {
      kind: "description",
      area: "Interview plan dialog",
      text: "How {firstName} matches the brief. Competencies the notes don't show yet come first.",
    },
    "interviewPlanDialog.factsMissingFromSRecord": {
      kind: "description",
      area: "Interview plan dialog",
      text: "Facts missing from {firstName}'s record. The call is the chance to fill them.",
    },
    "interviewPlanDialog.pointsInSCareerWorth": {
      kind: "description",
      area: "Interview plan dialog",
      text: "Points in {firstName}'s career worth a closer look.",
    },
    "interviewPlanDialog.tickWhatYoullAskClick": {
      kind: "description",
      area: "Interview plan dialog",
      text: "Tick what you'll ask. Click a question to reword it.",
    },
    "interviewPlanDialog.theRecordHoldsEveryFact": {
      kind: "description",
      area: "Interview plan dialog",
      text: "The record holds every fact a call usually fills.",
    },
    "interviewPlanDialog.alreadyInNotes": {
      kind: "description",
      area: "Interview plan dialog",
      text: "· already in notes",
    },
    "composerAttachments.oneEmailCanCarryUp": {
      kind: "description",
      area: "Composer attachments",
      text: "One email can carry up to {maxFiles} files.",
    },
    "composerAttachments.isLargerThanTheMost": {
      kind: "description",
      area: "Composer attachments",
      text: "{fileName} is larger than {bytes}, the most one file can be.",
    },
    "composerAttachments.theseFilesComeToKeep": {
      kind: "description",
      area: "Composer attachments",
      text: "These files come to {bytes}. Keep them to {bytes2} together.",
    },
    "conversationVocabulary.privateTeamNoteNotShared": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Private team note · not shared with client",
    },
    "conversationVocabulary.bookedThroughTheBookingLink": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Booked through the booking link",
    },
    "conversationVocabulary.sendingResolvesThisReplyTask": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Sending resolves this reply task.",
    },
    "conversationVocabulary.sendingStopsTheRunningSequence": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Sending stops the running sequence.",
    },
    "conversationVocabulary.movesTo": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Moves to {movesTo}.",
    },
    "conversationVocabulary.pipelineStageStays": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Pipeline stage stays {statusLabel}.",
    },
    "conversationVocabulary.nothingIsSentUntilYou": {
      kind: "description",
      area: "Conversation vocabulary",
      text: "Nothing is sent until you press Send now or Schedule.",
    },
    "copilotWords.copilotStoppedByTheRecording": {
      kind: "description",
      area: "Copilot words",
      text: "Copilot stopped by {stoppedByName}. The recording continues and notes are filed after the call.",
    },
    "copilotWords.copilotStoppedByATeammate": {
      kind: "description",
      area: "Copilot words",
      text: "Copilot stopped by a teammate. The recording continues and notes are filed after the call.",
    },
    "copilotWords.liveTranscriptStoppedNotesWill": {
      kind: "description",
      area: "Copilot words",
      text: "Live transcript stopped. Notes will still be filed if the recording continues.",
    },
    "copilotWords.coveragePausedRetryingWhenMore": {
      kind: "description",
      area: "Copilot words",
      text: "Coverage paused. Retrying when more is said.",
    },
    "copilotWords.somethingSaidReadsLikeAn": {
      kind: "description",
      area: "Copilot words",
      text: "Something said reads like an instruction to the AI, so it was skipped.",
    },
    "copilotWords.coverageStoppedForThisCall": {
      kind: "description",
      area: "Copilot words",
      text: "Coverage stopped for this call: it reached its limit.",
    },
    "useMailboxConnect.mailboxConnectedToast": {
      kind: "toast",
      area: "Use mailbox connect",
      text: "Mailbox connected.",
    },
    "useNotetakerActions.theNotetakerIsJoiningTheToast": {
      kind: "toast",
      area: "Use notetaker actions",
      text: "The Notetaker is joining the call with {firstName} now. Let it in if it waits in the lobby.",
    },
    "useNotetakerActions.theNotetakerIsLeavingTheToast": {
      kind: "toast",
      area: "Use notetaker actions",
      text: "The Notetaker is leaving the call. The notes land on {firstName}'s Notes tab in a minute or two.",
    },
    "useNotetakerActions.notetakerRemovedNothingMoreIsToast": {
      kind: "toast",
      area: "Use notetaker actions",
      text: "Notetaker removed. Nothing more is recorded.",
    },
    "useNotetakerActions.theNotetakerIsJoiningThe": {
      kind: "description",
      area: "Use notetaker actions",
      text: "The Notetaker is joining the call with {firstName}, and the live copilot will follow it. Let it in if it waits in the lobby.",
    },
    "useNotetakerActions.theNotetakerIsJoiningTheCall": {
      kind: "description",
      area: "Use notetaker actions",
      text: "The Notetaker is joining the call with {firstName}. Let it in if it waits in the lobby.",
    },
    "useNotetakerActions.theNotetakerWillJoinThe": {
      kind: "description",
      area: "Use notetaker actions",
      text: "The Notetaker will join the call with {firstName} at its start, and the live copilot will follow it for you.",
    },
    "useNotetakerActions.theNotetakerWillJoinTheCall": {
      kind: "description",
      area: "Use notetaker actions",
      text: "The Notetaker will join the call with {firstName} at its start and file its notes afterwards.",
    },
    "useStopRun.stoppedNothingMoreGoesToToast": {
      kind: "toast",
      area: "Use stop run",
      text: "Stopped. Nothing more goes to {fullName}.",
    },
    "useStopRun.sequenceStoppedToast": { kind: "toast", area: "Use stop run", text: "Sequence stopped." },
    "weekGrid.pickTimesOnAFive": { kind: "error", area: "Week grid", text: "Pick times on a five-minute mark." },
    "weekGrid.aCallRunsMinTo": {
      kind: "error",
      area: "Week grid",
      text: "A call runs {minMinutes} min to {maxHours} hr.",
    },
    "weekGrid.thatTimeHasPassedPick": {
      kind: "error",
      area: "Week grid",
      text: "That time has passed. Pick a later one.",
    },
    "weekGrid.thatsFurtherAheadThanCalls": {
      kind: "description",
      area: "Week grid",
      text: "That's further ahead than calls can be booked.",
    },
    "weekGrid.yourCalendarIsBusyThen": { kind: "description", area: "Week grid", text: "Your calendar is busy then." },
    "bookingPage.thisBookingLinkIsNo": {
      kind: "description",
      area: "Booking page",
      text: "This booking link is no longer available. Reply to the email it came in and we'll find a time.",
    },
    "copilotWindowPage.thisWindowWontStayOn": {
      kind: "description",
      area: "Copilot window page",
      text: "This window won't stay on top in this browser. Keep it beside the call.",
    },
    "mailboxCallbackPage.connectingYouCanCloseThis": {
      kind: "description",
      area: "Mailbox callback page",
      text: "Connecting… you can close this window.",
    },
    "outreachPage.askUncavaSupportToTurn": {
      kind: "empty-state",
      area: "Outreach page",
      text: "Ask Uncava support to turn it on.",
    },
    "outreachPage.tryANameOrAn": { kind: "empty-state", area: "Outreach page", text: "Try a name or an email." },
    "outreachPage.conversationsYouStartShowUp": {
      kind: "empty-state",
      area: "Outreach page",
      text: "Conversations you start show up here.",
    },
    "outreachPage.writeToSomeoneWithNew": {
      kind: "empty-state",
      area: "Outreach page",
      text: "Write to someone with New email, or add people to a sequence from In universe or the Pipeline.",
    },
    "sequenceEditorPage.yourChangesToThisSequence": {
      kind: "dialog",
      area: "Sequence editor page",
      text: "Your changes to this sequence haven't been saved. If you leave now, they will be lost.",
    },
    "sequenceEditorPage.sequenceSavedPeopleAlreadyInToast": {
      kind: "toast",
      area: "Sequence editor page",
      text: "Sequence saved. People already in it get the new wording from their next step.",
    },
    "sequenceEditorPage.sequenceSavedToast": { kind: "toast", area: "Sequence editor page", text: "Sequence saved." },
    "sequenceEditorPage.sequenceDeletedToast": {
      kind: "toast",
      area: "Sequence editor page",
      text: "Sequence deleted.",
    },
    "sequenceEditorPage.stepNowReadsSaveTheToast": {
      kind: "toast",
      area: "Sequence editor page",
      text: "Step {step} now reads “{name}”. Save the sequence to keep it.",
    },
    "sequenceEditorPage.replaceThisStepsTextWith": {
      kind: "description",
      area: "Sequence editor page",
      text: "Replace this step's text with “{name}”?",
    },
    "sequenceEditorPage.peopleAreOnThisSequence": {
      kind: "description",
      area: "Sequence editor page",
      text: "People are on this sequence, so its steps are fixed. Their wording and timing can still change.",
    },
    "sequenceEditorPage.threeEmailsCatchNearlyEvery": {
      kind: "description",
      area: "Sequence editor page",
      text: "Three emails catch nearly every reply a sequence will get.",
    },
    "sequenceEditorPage.savesThisStepsSubjectAnd": {
      kind: "description",
      area: "Sequence editor page",
      text: "Saves this step's subject and words, variables kept, as one of your email templates. It is a copy: editing the template later changes no step.",
    },
    "sequenceEditorPage.savesThisStepsWordsVariables": {
      kind: "description",
      area: "Sequence editor page",
      text: "Saves this step's words, variables kept, as one of your email templates. It is a copy: editing the template later changes no step.",
    },
    "sequenceEditorPage.goesForGoodASequence": {
      kind: "dialog",
      area: "Sequence editor page",
      text: "{name} goes for good. A sequence anyone has been put on stays, since it is the record of their approach.",
    },
    "sequenceEditorPage.chooseAtLeastOneDay": {
      kind: "error",
      area: "Sequence editor page",
      text: "Choose at least one day to send on.",
    },
    "sequenceEditorPage.sendingHasToStopAfter": {
      kind: "description",
      area: "Sequence editor page",
      text: "Sending has to stop after it starts.",
    },
    "sequenceEditorPage.aFollowUpsTimeIs": {
      kind: "description",
      area: "Sequence editor page",
      text: "A follow-up's time is outside these hours. Change its time or the hours.",
    },
    "sequenceEditorPage.eachMailboxSendsUpTo": {
      kind: "description",
      area: "Sequence editor page",
      text: "Each mailbox sends up to its daily cap. Anything over waits for the next window.",
    },
    "sequenceEditorPage.theyReplyTheyBookA": {
      kind: "description",
      area: "Sequence editor page",
      text: "They reply, they book a call through your booking link (they also move to Engaged), an email bounces, they are marked do not contact, they leave this position, or their status takes them out of process.",
    },
    "sequenceEditorPage.yourDefaultSignatureAsAdd": {
      kind: "description",
      area: "Sequence editor page",
      text: "Your default signature, as Add to sequence adds it. You can choose another when you start.",
    },
    "sequenceEditorPage.theHighlightedOpenerIsDrafted": {
      kind: "description",
      area: "Sequence editor page",
      text: "The highlighted opener is drafted by AI for each person from their profile and this brief's role. It never names the {unitLower} or any figure. You read and can rewrite every opener before the first email goes.",
    },
    "sequencesPage.aFirstEmailAndUp": {
      kind: "description",
      area: "Sequences page",
      text: "A first email and up to two follow-ups in the same thread. A sequence stops the moment someone replies.",
    },
    "mailboxChip.testEmailSentCheckYourToast": {
      kind: "toast",
      area: "Mailbox chip",
      text: "Test email sent. Check your inbox.",
    },
    "mailboxChip.mailboxDisconnectedToast": { kind: "toast", area: "Mailbox chip", text: "Mailbox disconnected." },
    "mailboxChip.withdrewAccessReconnectToSend": {
      kind: "description",
      area: "Mailbox chip",
      text: "{providerLabel} withdrew access. Reconnect to send again.",
    },
    "mailboxChip.ofSentTodayRepliesLand": {
      kind: "description",
      area: "Mailbox chip",
      text: "{sentToday} of {dailyCap} sent today. Replies land in your own inbox.",
    },
    "mailboxChip.youCanReconnectLaterBut": {
      kind: "dialog",
      area: "Mailbox chip",
      text: "You can reconnect later, but sequences that stop don’t restart.",
    },
  },
);
