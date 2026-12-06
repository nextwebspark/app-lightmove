import { defineWording } from "../../lib/wording/wording";

/** The Confidential reports screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const confidentialReportsWording = defineWording(
  "confidentialReports",
  { page: "Confidential reports" },
  {
    "confidentialReportCard.theReportTheReadsOn": {
      kind: "description",
      area: "Confidential report card",
      text: "The report the {contactLower} reads on this candidate, in your firm's template — from the CV, the record, your calls and this assessment.",
    },
    "confidentialReportCard.readingTheCvTheRecord": {
      kind: "description",
      area: "Confidential report card",
      text: "Reading the CV, the record, your calls and this assessment. It keeps going if you close the drawer.",
    },
    "confidentialReportCard.theReportCreatedBeforeThis": {
      kind: "description",
      area: "Confidential report card",
      text: "The report created before this draft stays there",
    },
    "confidentialReportCard.couldntCreateTheDraft": {
      kind: "error",
      area: "Confidential report card",
      text: "Couldn't create the draft",
    },
    "confidentialReportCard.confidentialReportCreatedItIsToast": {
      kind: "toast",
      area: "Confidential report card",
      text: "Confidential report created. It is in Documents.",
    },
    "confidentialReportCard.theValuesAndYourChanges": {
      kind: "description",
      area: "Confidential report card",
      text: "The values and your changes to them go. Nothing in the record changes.",
    },
    "confidentialReportCard.removedFromDocumentsCreateIt": {
      kind: "description",
      area: "Confidential report card",
      text: "Removed from Documents — create it again to file a new copy",
    },
    "confidentialReportCard.changeTheValuesAndCreate": {
      kind: "description",
      area: "Confidential report card",
      text: "Change the values and create it again, as the next version",
    },
    "confidentialReportCard.itsDraftHasExpiredStart": {
      kind: "description",
      area: "Confidential report card",
      text: "Its draft has expired; start a new draft to change it",
    },
    "confidentialReportCard.readTheSourcesAgainYour": {
      kind: "description",
      area: "Confidential report card",
      text: "Read the sources again; your edits to this draft are replaced",
    },
    "confidentialReportCard.readTheSourcesAgainFor": {
      kind: "description",
      area: "Confidential report card",
      text: "Read the sources again for a new draft to edit",
    },
    "confidentialReportCard.aNewDraftForThe": {
      kind: "description",
      area: "Confidential report card",
      text: "A new draft for the same person, laid out in another of your templates",
    },
    "confidentialReportCard.thePdfCarriesTheDocx": {
      kind: "description",
      area: "Confidential report card",
      text: "The PDF carries {carries}; the DOCX is the report alone.",
    },
    "confidentialReportReview.isStillEmptyOnThe": {
      kind: "description",
      area: "Confidential report review",
      text: "{assessmentSection} is still empty on the Assessment tab. Write it there, or here for this report only. Left empty, this part is left out.",
    },
    "confidentialReportReview.leftEmptyThisIsLeft": {
      kind: "description",
      area: "Confidential report review",
      text: "Left empty, this is left out of the report.",
    },
    "confidentialReportReview.filledFromTheRecordNever": {
      kind: "description",
      area: "Confidential report review",
      text: "Filled from the record, never sent to the AI. Change it in Profile → Compensation.",
    },
    "confidentialReportReview.oneRoleALineAs": {
      kind: "description",
      area: "Confidential report review",
      text: "One role a line as Title · Dates, its remit on the next line, and each achievement starting “- ”.",
    },
    "confidentialReportReview.nothingOnTheCvOr": {
      kind: "description",
      area: "Confidential report review",
      text: "Nothing on the CV or the record — this section is left out.",
    },
    "confidentialReportReview.fromYourOwnProfileWhoever": {
      kind: "description",
      area: "Confidential report review",
      text: "From your own profile: whoever creates the report is named on it.",
    },
    "confidentialReportReview.settleWhereTheSourcesDisagree": {
      kind: "description",
      area: "Confidential report review",
      text: "Settle {count} where the sources disagree to create the report.",
    },
    "confidentialReportReview.giveTheCandidateAName": {
      kind: "error",
      area: "Confidential report review",
      text: "Give the candidate a name to create the report.",
    },
    "confidentialReportReview.changesHereGoIntoThis": {
      kind: "description",
      area: "Confidential report review",
      text: "Changes here go into this report only — to correct the record, edit the Profile.",
    },
    "confidentialReportReview.onePartIsEmpty": {
      kind: "description",
      area: "Confidential report review",
      text: "1 part is empty and will be left out. Changes here go into this report only — to correct the record, edit the Profile.",
    },
    "confidentialReportReview.partsAreEmpty": {
      kind: "description",
      area: "Confidential report review",
      text: "{count} are empty and will be left out. Changes here go into this report only — to correct the record, edit the Profile.",
    },
    "confidentialReportReview.whatAsksTheAiTo": {
      kind: "help",
      area: "Confidential report review",
      text: "What {templateName} asks the AI to write",
    },
    "confidentialReportReview.whatTheTemplateAsksTheAi": {
      kind: "help",
      area: "Confidential report review",
      text: "What the template asks the AI to write",
    },
    "createConfidentialReportDialog.forOnYouCheckEvery": {
      kind: "description",
      area: "Create confidential report dialog",
      text: "For {candidateName} on {positionTitle}. You check every value before it is created.",
    },
    "createConfidentialReportDialog.seenByYourTeamOnly": {
      kind: "dialog",
      area: "Create confidential report dialog",
      text: "Seen by your team only",
    },
    "createConfidentialReportDialog.noCvOnFileCareer": {
      kind: "dialog",
      area: "Create confidential report dialog",
      text: "No CV on file. Career and education will come from the record, which can be out of date.",
    },
    "createConfidentialReportDialog.careerAndEducationComeFrom": {
      kind: "dialog",
      area: "Create confidential report dialog",
      text: "Career and education come from the CV first. Package, notice, mobility and motivation come from the record, then this assessment, then your calls and notes. Where they disagree, you choose.",
    },
    "disputedValueChoices.theSourcesDisagreePickThe": {
      kind: "description",
      area: "Disputed value choices",
      text: "The sources disagree. Pick the one the report should say:",
    },
    "reportAttachmentList.addedUntouchedAtTheEnd": {
      kind: "description",
      area: "Report attachment list",
      text: "Added untouched at the end of the PDF — each file's own pages, no retyping. The DOCX is the report alone.",
    },
    "reportAttachmentList.noDocumentOnFileCan": {
      kind: "empty-state",
      area: "Report attachment list",
      text: "No document on file can go into the PDF yet.",
    },
    "reportAttachmentList.cantBeAddedToThe": {
      kind: "description",
      area: "Report attachment list",
      text: "Can't be added to the PDF — untick it to create the report",
    },
    "reportAttachmentList.atMostDocumentsUntickOne": {
      kind: "description",
      area: "Report attachment list",
      text: "At most {mostAttachments} documents — untick one to add another",
    },
    "reportCompetencies.nothingIsScoredOnThe": {
      kind: "description",
      area: "Report competencies",
      text: "Nothing is scored on the Assessment tab yet, so the report leaves this section out.",
    },
    "reportCompetencies.fromTheAssessmentTabAs": {
      kind: "description",
      area: "Report competencies",
      text: "From the Assessment tab, as scored now. To change a score, change it there; the report follows.",
    },
    "templateChoiceBlock.theReadingKeptTheOther": {
      kind: "description",
      area: "Template choice block",
      text: "The reading kept “{options}”. The other is removed from each report.",
    },
    "templateLeftoversBlock.leftAsTheTemplateHas": {
      kind: "description",
      area: "Template leftovers block",
      text: "Left as the template has it",
    },
    "templateLeftoversBlock.noPartFillsTheseLines": {
      kind: "description",
      area: "Template leftovers block",
      text: "No part fills these lines, and they read like the template's own examples. A line you keep prints in every report word for word; one you remove is taken out.",
    },
    "templateNotices.filledFromTheCvThe": {
      kind: "description",
      area: "Template notices",
      text: "{countOfParts} filled from the CV, the record and the assessment",
    },
    "templateNotices.itsOwnTagsAreUsed": {
      kind: "description",
      area: "Template notices",
      text: "Its own tags are used as they are",
    },
    "templateNotices.toConfirmBeforePublishing": {
      kind: "description",
      area: "Template notices",
      text: "{countOfParts} to confirm before publishing",
    },
    "templatePartRow.neverWrittenOrGuessedBy": {
      kind: "description",
      area: "Template part row",
      text: "Never written or guessed by the AI. Filled only from what the candidate wrote or a researcher entered; otherwise as “If empty” says.",
    },
    "templatePartRow.thisTemplateCarriesItsOwn": {
      kind: "description",
      area: "Template part row",
      text: "This template carries its own tags: change what fills a part in Word and replace the file.",
    },
    "templatePartRow.theReadingCouldNotPlace": {
      kind: "description",
      area: "Template part row",
      text: "The reading could not place this part. Pick what fills it, keep the template's words, or leave them out.",
    },
    "templatePartRow.sayWhatTheAiShould": {
      kind: "description",
      area: "Template part row",
      text: "Say what the AI should write here, then confirm it.",
    },
    "templatePartRow.checkWhatFillsThisPart": {
      kind: "description",
      area: "Template part row",
      text: "Check what fills this part, then confirm it.",
    },
    "templatePartRow.sayWhatTheAiShouldWrite": {
      kind: "error",
      area: "Template part row",
      text: "Say what the AI should write here.",
    },
    "templateRatingBlock.scoreOutOf": { kind: "description", area: "Template rating block", text: "Score out of 10" },
    "templateRatingBlock.eachBandMustEndAbove": {
      kind: "description",
      area: "Template rating block",
      text: "Each band must end above the one before it, and below 10.",
    },
    "templateRatingBlock.nameEachLevelAReport": {
      kind: "description",
      area: "Template rating block",
      text: "Name each level: a report writes its name.",
    },
    "templateRatingBlock.nameTheLevelsAsThe": {
      kind: "description",
      area: "Template rating block",
      text: "Name the levels, as the template's legend does.",
    },
    "templateRatingBlock.aScoreOnABoundary": {
      kind: "description",
      area: "Template rating block",
      text: "A score on a boundary takes the higher level. Equal bands by default.",
    },
    "templateRatingBlock.eachReportListsTheCompetencies": {
      kind: "description",
      area: "Template rating block",
      text: "Each report lists the competencies of its own position's brief, scored on the Assessment tab.",
    },
    "templateRatingBlock.eachRowTakesTheScore": {
      kind: "description",
      area: "Template rating block",
      text: "Each row takes the score of the scorecard criterion with the same name. A row with no match asks the researcher on the report.",
    },
    "templateRatingBlock.checkTheLevelsNamesAnd": {
      kind: "description",
      area: "Template rating block",
      text: "Check the levels' names and bands, and whether these rows are examples.",
    },
    "templateRatingBlock.aCompetencyWithNoScore": {
      kind: "description",
      area: "Template rating block",
      text: "A competency with no score on the scorecard asks the researcher on the report. The AI never sets a rating.",
    },
    "templateRepeatBlock.checkInThePreviewThat": {
      kind: "description",
      area: "Template repeat block",
      text: "Check in the preview that each item prints once, then confirm.",
    },
    "uploadTemplateDialog.uploadYourFirmsReportLayout": {
      kind: "description",
      area: "Upload template dialog",
      text: "Upload your firm's report layout as it is: example text and empty boxes are fine. Uncava reads where each part goes, and you check it before anyone can use it.",
    },
    "uploadTemplateDialog.changedATemplateYouDownloaded": {
      kind: "dialog",
      area: "Upload template dialog",
      text: "Changed a template you downloaded from here? Upload it back: its tags are used as they are, without reading it again.",
    },
    "uploadTemplateDialog.usuallyUnderAMinuteYou": {
      kind: "description",
      area: "Upload template dialog",
      text: "Usually under a minute. You can close this: the template waits in the list as a Draft.",
    },
    "uploadTemplateDialog.readFromStandardsOwnTags": {
      kind: "description",
      area: "Upload template dialog",
      text: "Read from Standard's own tags",
    },
    "uploadTemplateDialog.wellFill": {
      kind: "description",
      area: "Upload template dialog",
      text: "We'll fill {countOfParts}",
    },
    "uploadTemplateDialog.toConfirmBeforeResearchersCan": {
      kind: "description",
      area: "Upload template dialog",
      text: "{countOfParts} to confirm before researchers can use it. Review the fields to see what fills each part.",
    },
    "uploadTemplateDialog.whatResearchersSeeWhenThey": {
      kind: "help",
      area: "Upload template dialog",
      text: "What researchers see when they pick a template.",
    },
    "reportAttachments.itsOwnPages": {
      kind: "description",
      area: "Report attachments",
      text: "{version} · its own pages",
    },
    "reportAttachments.theImageOnItsOwn": {
      kind: "description",
      area: "Report attachments",
      text: "{version} · the image on its own page",
    },
    "reportAttachments.itsOwnLayoutConverted": {
      kind: "description",
      area: "Report attachments",
      text: "{version} · its own layout, converted",
    },
    "reportAttachments.addedAfterTheReportIn": {
      kind: "description",
      area: "Report attachments",
      text: "{count} added after the report, in this order",
    },
    "reportAttachments.nothingAttachedThePdfIs": {
      kind: "description",
      area: "Report attachments",
      text: "Nothing attached — the PDF is the report alone",
    },
    "reportTemplates.nothingInsideIsFilledYet": {
      kind: "description",
      area: "Report templates",
      text: "Nothing inside is filled yet, so each item would print the template's example. Read the template again and say what the AI missed.",
    },
    "reportTemplates.oneMoreExampleBlockKept": {
      kind: "description",
      area: "Report templates",
      text: "1 more example block follows the first, and each report keeps it.",
    },
    "reportTemplates.oneMoreExampleBlockTakenOut": {
      kind: "description",
      area: "Report templates",
      text: "1 more example block follows the first, taken out of each report.",
    },
    "reportTemplates.moreExampleBlocksKept": {
      kind: "description",
      area: "Report templates",
      text: "{examples} more example blocks follow the first, and each report keeps them.",
    },
    "reportTemplates.moreExampleBlocksTakenOut": {
      kind: "description",
      area: "Report templates",
      text: "{examples} more example blocks follow the first, taken out of each report.",
    },
    "reportTemplates.theTemplateHasMoreText": {
      kind: "description",
      area: "Report templates",
      text: "The template has more text than one reading takes. Remove example passages it repeats, then replace the file.",
    },
    "reportTemplates.theAiCouldntBeReached": {
      kind: "description",
      area: "Report templates",
      text: "The AI couldn't be reached. Read it again in a few minutes.",
    },
    "reportTemplates.noPartOfTheTemplate": {
      kind: "description",
      area: "Report templates",
      text: "No part of the template matched what Uncava knows about a candidate. Read it again with a hint, or tag it in Word.",
    },
    "reportTemplates.saveTheTemplateAgainIn": {
      kind: "description",
      area: "Report templates",
      text: "Save the template again in Word and replace the file.",
    },
    "reportTemplates.theReadingStoppedBeforeIt": {
      kind: "description",
      area: "Report templates",
      text: "The reading stopped before it finished. Read it again.",
    },
    "reportTemplates.waitForTheReadingTo": {
      kind: "description",
      area: "Report templates",
      text: "Wait for the reading to finish to publish",
    },
    "reportTemplates.readItAgainOrReplace": {
      kind: "description",
      area: "Report templates",
      text: "Read it again, or replace the file, to publish",
    },
    "templatePicker.notReadyYetAnAdmin": {
      kind: "description",
      area: "Template picker",
      text: "Not ready yet · an admin is still reviewing its fields",
    },
    "templatePicker.builtInBrandedWithYour": {
      kind: "description",
      area: "Template picker",
      text: "Built in · branded with your workspace",
    },
    "reportTemplateReviewPage.thisTemplateWasDeletedToast": {
      kind: "toast",
      area: "Report template review page",
      text: "This template was deleted.",
    },
    "reportTemplateReviewPage.isReadyResearchersCanPickToast": {
      kind: "toast",
      area: "Report template review page",
      text: "{name} is ready: researchers can pick it on the Assessment tab",
    },
    "reportTemplateReviewPage.isNowTheDefaultForToast": {
      kind: "toast",
      area: "Report template review page",
      text: "{name} is now the default for new reports",
    },
    "reportTemplateReviewPage.readingTheTemplateAgainWithToast": {
      kind: "toast",
      area: "Report template review page",
      text: "Reading the template again with your hint. Parts you confirmed stay as they are.",
    },
    "reportTemplateReviewPage.readingTheTemplateAgainPartsToast": {
      kind: "toast",
      area: "Report template review page",
      text: "Reading the template again. Parts you confirmed stay as they are.",
    },
    "reportTemplateReviewPage.theNewFileIsBeingToast": {
      kind: "toast",
      area: "Report template review page",
      text: "The new file is being read. What you confirmed carries over where the same part is found.",
    },
    "reportTemplateReviewPage.textToast": {
      kind: "toast",
      area: "Report template review page",
      text: "{title}. {line}",
    },
    "reportTemplateReviewPage.readingTheTemplateUsuallyUnder": {
      kind: "description",
      area: "Report template review page",
      text: "Reading the template… Usually under a minute. What it finds appears here.",
    },
    "reportTemplateReviewPage.thisFileCarriesStandardsOwn": {
      kind: "description",
      area: "Report template review page",
      text: "This file carries Standard's own tags, so it is filled as Standard is: nothing here to confirm.",
    },
    "reportTemplateReviewPage.somethingReadWrong": {
      kind: "description",
      area: "Report template review page",
      text: "Something read wrong?",
    },
    "reportTemplateReviewPage.partsYouConfirmedStayAs": {
      kind: "description",
      area: "Report template review page",
      text: "Parts you confirmed stay as they are. Or fix it in Word: download the tagged template, change the tags, and replace the file. A tagged file is used as it is, without reading it again.",
    },
    "reportTemplateReviewPage.readFromTheBodyText": {
      kind: "help",
      area: "Report template review page",
      text: "Read from the body text. What the AI writes is in this language.",
    },
    "reportTemplateReviewPage.addedUntouchedAtTheEnd": {
      kind: "description",
      area: "Report template review page",
      text: "Added untouched at the end of the PDF; the researcher can change them on each report.",
    },
    "reportTemplatesPage.isNowTheDefaultForToast": {
      kind: "toast",
      area: "Report templates page",
      text: "{name} is now the default for new reports",
    },
    "reportTemplatesPage.deletedReportsAlreadyCreatedFromToast": {
      kind: "toast",
      area: "Report templates page",
      text: "{name} deleted. Reports already created from it stay in Documents.",
    },
    "reportTemplatesPage.textToast": { kind: "toast", area: "Report templates page", text: "{title}. {line}" },
    "reportTemplatesPage.theWordLayoutsYourConfidential": {
      kind: "description",
      area: "Report templates page",
      text: "The Word layouts your confidential reports on candidates are written in. Researchers create one from a candidate's Assessment tab, in the default unless they pick another. Standard is built in, so reports work before you upload anything.",
    },
    "reportTemplatesPage.uncavasLayoutInYourBranding": {
      kind: "description",
      area: "Report templates page",
      text: "Uncava's layout in your branding: your logo, accent colour and contact",
    },
    "reportTemplatesPage.aReportAlreadyCreatedKeeps": {
      kind: "description",
      area: "Report templates page",
      text: "A report already created keeps the template it was made in. Replacing or deleting a template changes only reports created after.",
    },
    "reportTemplatesPage.itsTheDefaultNewReports": {
      kind: "dialog",
      area: "Report templates page",
      text: "It's the default. New reports go back to Standard.",
    },
    "reportTemplatesPage.theDefaultForNewReports": {
      kind: "description",
      area: "Report templates page",
      text: "The default for new reports",
    },
    "reportTemplatesPage.draftReadItAgainOr": {
      kind: "description",
      area: "Report templates page",
      text: "Draft: read it again, or replace the file",
    },
    "reportTemplatesPage.draftConfirmBeforeResearchersCan": {
      kind: "description",
      area: "Report templates page",
      text: "Draft: confirm {countOfParts} before researchers can use it",
    },
    "reportTemplatesPage.draftReadyToPublish": {
      kind: "description",
      area: "Report templates page",
      text: "Draft: ready to publish",
    },
    "standardBrandingPage.brandingSavedToast": {
      kind: "toast",
      area: "Standard branding page",
      text: "Branding saved",
    },
    "standardBrandingPage.printLogoUploadedToast": {
      kind: "toast",
      area: "Standard branding page",
      text: "Print logo uploaded",
    },
    "standardBrandingPage.reportsUseTheWorkspaceLogoToast": {
      kind: "toast",
      area: "Standard branding page",
      text: "Reports use the workspace logo again",
    },
    "standardBrandingPage.pxPngUsedOnConfidential": {
      kind: "description",
      area: "Standard branding page",
      text: "{widthPx} × {heightPx} px · PNG · used on confidential reports only",
    },
    "standardBrandingPage.pxJpegUsedOnConfidential": {
      kind: "description",
      area: "Standard branding page",
      text: "{widthPx} × {heightPx} px · JPEG · used on confidential reports only",
    },
    "standardBrandingPage.fromGeneralIfItLooks": {
      kind: "description",
      area: "Standard branding page",
      text: "From General. If it looks soft on paper, upload a print-quality copy for reports.",
    },
    "standardBrandingPage.theWorkspaceNameIsSet": {
      kind: "description",
      area: "Standard branding page",
      text: "The workspace name is set in your accent colour instead. Upload a logo here, or add one in General.",
    },
    "standardBrandingPage.uncavasLayoutInYourBranding": {
      kind: "description",
      area: "Standard branding page",
      text: "Uncava's layout in your branding: the cover, candidate details, package, career, education, the evaluation, competency ratings and the consultant's contact. A section with nothing to show is left out.",
    },
    "standardBrandingPage.thisLogoIsPxWide": {
      kind: "description",
      area: "Standard branding page",
      text: "This logo is {widthPx} px wide and may print blurred. Upload one at least 600 px wide.",
    },
    "standardBrandingPage.pngOrJpegUpTo": {
      kind: "description",
      area: "Standard branding page",
      text: "PNG or JPEG, up to 2 MB. At least 600 px wide prints sharp.",
    },
    "standardBrandingPage.headingsRulesAndTheRating": {
      kind: "description",
      area: "Standard branding page",
      text: "Headings, rules and the rating bars",
    },
    "standardBrandingPage.enterAColourAsSix": {
      kind: "error",
      area: "Standard branding page",
      text: "Enter a colour as six hex digits, like #0F5C63.",
    },
    "standardBrandingPage.againstWhiteHeadingsAndRating": {
      kind: "description",
      area: "Standard branding page",
      text: "{contrast} : 1 against white. Headings and rating bars this light are hard to read in print: pick a colour of at least 4.5 : 1.",
    },
    "standardBrandingPage.showPreparedWithUncavaOn": {
      kind: "description",
      area: "Standard branding page",
      text: "Show “Prepared with Uncava” on the last page",
    },
    "standardBrandingPage.aSmallLineAtThe": {
      kind: "description",
      area: "Standard branding page",
      text: "A small line at the foot of the report's last page, before any attached documents. Only Standard carries it; your own templates never do.",
    },
    "standardBrandingPage.tickedOnEveryNewReport": {
      kind: "description",
      area: "Standard branding page",
      text: "Ticked on every new report; the researcher can untick them or tick more. They are added untouched at the end of the PDF, never to the Word file.",
    },
    "standardBrandingPage.theFullPreviewIsA": {
      kind: "description",
      area: "Standard branding page",
      text: "The full preview is a PDF of every page, in the branding on screen.",
    },
    "standardBrandingPage.theFullPreviewDownloadsAs": {
      kind: "description",
      area: "Standard branding page",
      text: "The full preview downloads as a Word file, in the branding on screen.",
    },
  },
);
