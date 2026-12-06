import { defineWording } from "../../lib/wording/wording";

/** The Email templates screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const emailTemplatesWording = defineWording(
  "emailTemplates",
  { page: "Email templates" },
  {
    "emailTemplateEditor.tooLongShortenItTo": {
      kind: "description",
      area: "Email template editor",
      text: "Too long. Shorten it to {bodyMaxLength} characters.",
    },
    "emailTemplateEditor.templateSavedToast": { kind: "toast", area: "Email template editor", text: "Template saved" },
    "emailTemplateEditor.ownersTemplateSharedWithTheWorkspace": {
      kind: "description",
      area: "Email template editor",
      text: "{fullName}'s template, shared with the workspace. You can change it as an admin: everyone who uses it next gets your version, and the change is in the audit log.",
    },
    "emailTemplateEditor.colleaguesTemplateSharedWithTheWorkspace": {
      kind: "description",
      area: "Email template editor",
      text: "A colleague's template, shared with the workspace. You can change it as an admin: everyone who uses it next gets your version, and the change is in the audit log.",
    },
    "emailTemplateEditor.sharedWithTheWorkspaceA": {
      kind: "description",
      area: "Email template editor",
      text: "Shared with the workspace. A change reaches everyone who uses it next, and is recorded in the audit log.",
    },
    "emailTemplateEditor.optionalUsedOnlyByA": {
      kind: "help",
      area: "Email template editor",
      text: "Optional. Used only by a new email; a reply keeps its own.",
    },
    "emailTemplateEditor.yourDefaultSignatureIncludeSignature": {
      kind: "description",
      area: "Email template editor",
      text: "Your default signature. Include signature adds the sender's own when the email goes; a template never holds one.",
    },
    "emailTemplateEditor.everyoneOnTheTeamCan": {
      kind: "description",
      area: "Email template editor",
      text: "Everyone on the team can use it, filled with their own name and booking link. Only you and admins can change or delete it.",
    },
    "saveAsTemplateDialog.theWordsAsWrittenVariables": {
      kind: "description",
      area: "Save as template dialog",
      text: "The words as written, variables included. Your signature is never part of a template.",
    },
    "saveAsTemplateDialog.savedAsToast": { kind: "toast", area: "Save as template dialog", text: "Saved as {name}" },
    "saveAsTemplateDialog.everyoneOnTheTeamCan": {
      kind: "dialog",
      area: "Save as template dialog",
      text: "Everyone on the team can use it, filled with their own name and booking link. Only you and admins can change or delete it.",
    },
    "stepTemplatePicker.sequenceEmailsArePlainText": {
      kind: "description",
      area: "Step template picker",
      text: "Sequence emails are plain text: bold, lists and links come in as plain words.",
    },
    "stepTemplatePicker.noTemplateMatches": {
      kind: "description",
      area: "Step template picker",
      text: "No template matches “{query}”.",
    },
    "stepTemplatePicker.theTemplatesSubjectComesInto": {
      kind: "description",
      area: "Step template picker",
      text: "The template's subject comes into the first email too. A copy: editing the template later changes no step.",
    },
    "stepTemplatePicker.followUpsReplyInThe": {
      kind: "description",
      area: "Step template picker",
      text: "Follow-ups reply in the thread, so a template's subject is left out. A copy: editing the template later changes no step.",
    },
    "templatePicker.noTemplateMatches": {
      kind: "description",
      area: "Template picker",
      text: "No template matches “{query}”.",
    },
    "templatePicker.noTemplatesYetSaveThis": {
      kind: "empty-state",
      area: "Template picker",
      text: "No templates yet. Save this email as one.",
    },
    "templatePicker.pickATemplateToRead": {
      kind: "description",
      area: "Template picker",
      text: "Pick a template to read it with this executive's details.",
    },
    "stepTemplates.charactersAsPlainTextA": {
      kind: "description",
      area: "Step templates",
      text: "{length} characters as plain text: a sequence email holds {stepBodyLimit}.",
    },
    "stepTemplates.thisStepHasNoWords": {
      kind: "description",
      area: "Step templates",
      text: "This step has no words of its own to save.",
    },
    "templateVariables.aBookingLinkCannotHave": {
      kind: "description",
      area: "Template variables",
      text: "A booking link cannot have a fallback.",
    },
    "settingsEmailTemplatesPage.duplicatedAsAPersonalTemplateToast": {
      kind: "toast",
      area: "Settings email templates page",
      text: "Duplicated as a personal template",
    },
    "settingsEmailTemplatesPage.deletedToast": {
      kind: "toast",
      area: "Settings email templates page",
      text: "{name} deleted",
    },
    "settingsEmailTemplatesPage.variablesFillInForEach": {
      kind: "description",
      area: "Settings email templates page",
      text: "Variables fill in for each executive when you write the email, as in a sequence. Apply it from Templates in any email or reply.",
    },
    "settingsEmailTemplatesPage.emailsAndRepliesYouSend": {
      kind: "description",
      area: "Settings email templates page",
      text: "Emails and replies you send again and again. Apply one from Templates in the composer, or copy one into a sequence step.",
    },
    "settingsEmailTemplatesPage.yourSharedTemplateEveryoneLosesIt": {
      kind: "dialog",
      area: "Settings email templates page",
      text: "It is shared with the workspace: everyone loses it, not only you. Emails already sent from it are kept.",
    },
    "settingsEmailTemplatesPage.ownersSharedTemplateEveryoneLosesIt": {
      kind: "dialog",
      area: "Settings email templates page",
      text: "It is shared with the workspace: everyone loses it, not only you. It is {fullName}'s. Emails already sent from it are kept.",
    },
    "settingsEmailTemplatesPage.colleaguesSharedTemplateEveryoneLosesIt": {
      kind: "dialog",
      area: "Settings email templates page",
      text: "It is shared with the workspace: everyone loses it, not only you. It is a colleague's. Emails already sent from it are kept.",
    },
    "settingsEmailTemplatesPage.itCantBeBroughtBack": {
      kind: "dialog",
      area: "Settings email templates page",
      text: "It can't be brought back. Emails already sent from it are kept.",
    },
    "settingsEmailTemplatesPage.ownersTemplateDuplicateItToast": {
      kind: "toast",
      area: "Settings email templates page",
      text: "{fullName}'s template: duplicate it to change a copy of your own",
    },
    "settingsEmailTemplatesPage.colleaguesTemplateDuplicateItToast": {
      kind: "toast",
      area: "Settings email templates page",
      text: "A colleague's template: duplicate it to change a copy of your own",
    },
    "settingsEmailTemplatesPage.youKeepTheMostThere": {
      kind: "description",
      area: "Settings email templates page",
      text: "You keep {limit}, the most there can be.",
    },
    "settingsEmailTemplatesPage.ownersDuplicateItToMake": {
      kind: "description",
      area: "Settings email templates page",
      text: "{fullName}'s. Duplicate it to make a copy of your own.",
    },
    "settingsEmailTemplatesPage.colleaguesDuplicateItToMake": {
      kind: "description",
      area: "Settings email templates page",
      text: "A colleague's. Duplicate it to make a copy of your own.",
    },
    "settingsEmailTemplatesPage.noTemplateMatches": {
      kind: "description",
      area: "Settings email templates page",
      text: "No template matches “{query}”.",
    },
    "settingsEmailTemplatesPage.noneHereYet": {
      kind: "description",
      area: "Settings email templates page",
      text: "None here yet.",
    },
    "settingsEmailTemplatesPage.youKeepTemplatesTheMost": {
      kind: "description",
      area: "Settings email templates page",
      text: "You keep {limit} templates, the most there can be. Delete one to make another.",
    },
  },
);
