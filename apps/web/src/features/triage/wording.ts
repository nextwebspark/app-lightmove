import { defineWording } from "../../lib/wording/wording";

export const companiesWording = defineWording(
  "companies",
  { page: "Companies" },
  {
    "addCompanyPanel.isInThisMandateToast": {
      kind: "toast",
      area: "Add company panel",
      text: "{companyName} is in this mandate — {label}",
    },
    "addCompanyPanel.isAlreadyInThisMandateToast": {
      kind: "toast",
      area: "Add company panel",
      text: "{companyName} is already in this mandate — {label}",
    },
    "addCompanyPanel.alreadyInThisMandateToast": {
      kind: "toast",
      area: "Add company panel",
      text: "{companyName} is already in this mandate",
    },
    "addCompanyPanel.forACompanyTheMarket": {
      kind: "description",
      area: "Add company panel",
      text: "For a company the market export does not carry. Only the name is required.",
    },
    "addCompanyPanel.searchTheMarketFirstA": {
      kind: "description",
      area: "Add company panel",
      text: "Search the market first — a company it carries brings its own figures with it.",
    },
    "addCompanyPanel.addedToast": { kind: "toast", area: "Add company panel", text: "{companyName} added" },
    "addCompanyPanel.typeAtLeastCharactersTo": {
      kind: "description",
      area: "Add company panel",
      text: "Type at least {minSearchLength} characters to search the company universe.",
    },
    "addCompanyPanel.theCompanyUniverseCouldNot": {
      kind: "description",
      area: "Add company panel",
      text: "The company universe could not be searched. Try again in a moment.",
    },
    "addCompanyPanel.nothingInTheMarketMatches": {
      kind: "description",
      area: "Add company panel",
      text: "Nothing in the market matches “{query}”.",
    },
    "addCompanyPanel.theRestOfItsRecord": {
      kind: "description",
      area: "Add company panel",
      text: "The rest of its record could not be read. Adding it still takes the market's own figures.",
    },
    "addCompanyPanel.readingTheRestOfIts": {
      kind: "description",
      area: "Add company panel",
      text: "Reading the rest of its record…",
    },
    "addCompanyPanel.theExportCarriesNoDescription": {
      kind: "description",
      area: "Add company panel",
      text: "The export carries no description for this company.",
    },
    "addCompanyPanel.yourOwnRemarkOnThis": {
      kind: "help",
      area: "Add company panel",
      text: "Your own remark on this company, for this mandate.",
    },
    "addExecutiveChoice.searchThisCompanyAndReview": {
      kind: "help",
      area: "Add executive choice",
      text: "Search this company and review who fits",
    },
    "addExecutiveChoice.pasteTheirLinkedinProfileOr": {
      kind: "help",
      area: "Add executive choice",
      text: "Paste their LinkedIn profile, or type them in",
    },
    "candidateRecordPage.noExecutivesOnThisPage": {
      kind: "description",
      area: "Candidate record page",
      text: "No executives on this page.",
    },
    "candidateRecordPage.thisListCouldNotBe": {
      kind: "description",
      area: "Candidate record page",
      text: "This list could not be loaded.",
    },
    "candidateRecordPage.noExecutivesMatchThatSearch": {
      kind: "description",
      area: "Candidate record page",
      text: "No executives match that search.",
    },
    "candidateRecordPage.noExecutivesOnYet": {
      kind: "empty-state",
      area: "Candidate record page",
      text: "No executives on {stageLabel} yet.",
    },
    "companyDrawer.columnsSavedToast": { kind: "toast", area: "Company drawer", text: "Columns saved" },
    "companyDrawer.updatedToast": { kind: "toast", area: "Company drawer", text: "{companyName} updated" },
    "companyDrawer.theseFieldsComeFromThe": {
      kind: "dialog",
      area: "Company drawer",
      text: "These fields come from the market export and are refreshed by it, so they are not editable here. Your team's notes are yours.",
    },
    "companyFactsForm.yourOwnRemarkOnThis": {
      kind: "help",
      area: "Company facts form",
      text: "Your own remark on this company, for this mandate.",
    },
    "companyFactsSections.noDescriptionWasCapturedFor": {
      kind: "description",
      area: "Company facts sections",
      text: "No description was captured for this company.",
    },
    "companyNotesTab.noteSavedToast": { kind: "toast", area: "Company notes tab", text: "Note saved" },
    "companyNotesTab.noNotesYetWhatYour": {
      kind: "empty-state",
      area: "Company notes tab",
      text: "No notes yet. What your team learns about this company for this position sits here. {contacts} never see notes.",
    },
    "declineCompanyDialog.backToUniverseBringsThe": {
      kind: "dialog",
      area: "Decline company dialog",
      text: "Back to universe brings the company and everyone at it back.",
    },
    "importEnrichmentChoice.onlyLookupsAreLeftThis": {
      kind: "error",
      area: "Import choice",
      text: "Only {allowanceLeft} lookups are left this month — untick enrichment or import fewer rows.",
    },
    "importEnrichmentChoice.mapALinkedinColumnTo": {
      kind: "description",
      area: "Import choice",
      text: "Map a LinkedIn column to enrich.",
    },
    "importEnrichmentChoice.filesWithMoreThanLinkedin": {
      kind: "description",
      area: "Import choice",
      text: "Files with more than {autoEnrichLimit} LinkedIn links aren't enriched automatically.",
    },
    "importEnrichmentChoice.fillsEmptyFieldsOnlyWhat": {
      kind: "description",
      area: "Import choice",
      text: "Fills empty fields only — what your file says is kept. Looks up {lookups}. Your workspace is responsible for telling these people their profile was looked up.",
    },
    "importSpreadsheetDialog.companiesPeopleOrBothOne": {
      kind: "help",
      area: "Import spreadsheet dialog",
      text: "Companies, people, or both — one row per person at a company. Nothing is written until you have confirmed the columns.",
    },
    "importSpreadsheetDialog.notSureOfTheFormat": {
      kind: "dialog",
      area: "Import spreadsheet dialog",
      text: "Not sure of the format?",
    },
    "importSpreadsheetDialog.ratherStartFromAFile": {
      kind: "dialog",
      area: "Import spreadsheet dialog",
      text: "Rather start from a file we already understand?",
    },
    "importSpreadsheetDialog.nameTheNewColumnOr": {
      kind: "dialog",
      area: "Import spreadsheet dialog",
      text: "Name the new column, or choose Don't import.",
    },
    "manageColumnsDialog.addedToTheGridToast": {
      kind: "toast",
      area: "Manage columns dialog",
      text: "{label} added to the grid",
    },
    "manageColumnsDialog.thisMandateHasOnlyThe": {
      kind: "dialog",
      area: "Manage columns dialog",
      text: "This mandate has only the built-in columns. Add one below, or import a spreadsheet and any column it carries that we do not have becomes one.",
    },
    "removeCompanyDialog.thisRemovesFromThisMandate": {
      kind: "dialog",
      area: "Remove company dialog",
      text: "This removes {companyName} from this mandate — the stage it reached and your team's notes on it go with it.",
    },
    "removeCompanyDialog.theCompanyItselfIsNot": {
      kind: "dialog",
      area: "Remove company dialog",
      text: "The company itself is not deleted. It stays in the market, findable on Strategy, and untouched for every other mandate.",
    },
    "triageCompanyTable.thatListCouldNotBe": {
      kind: "error",
      area: "Company table",
      text: "That list could not be loaded. Refresh, or check you still have access to this mandate.",
    },
    "triageCompanyTable.employerNotInTheUniverse": {
      kind: "description",
      area: "Company table",
      text: "Employer not in the universe",
    },
    "triageVocabulary.removeFromThisMandateNot": {
      kind: "description",
      area: "Vocabulary",
      text: "Remove {name} from this mandate — not remembered; use Decline to keep it ruled out",
    },
    "triageVocabulary.removeFromThisMandate": {
      kind: "description",
      area: "Vocabulary",
      text: "Remove {name} from this mandate",
    },
    "useLineSelection.rowsCanBeTickedAtToast": {
      kind: "toast",
      area: "Line selection",
      text: "{max} rows can be ticked at once",
    },
    "useLineSelection.rowsCanBeTickedAtOnceToast": {
      kind: "toast",
      area: "Line selection",
      text: "{max} rows can be ticked at once — the first {max} are ticked",
    },
    "triageStagePage.tickCompaniesOnTheTable": {
      kind: "description",
      area: "Stage page",
      text: "Tick companies on the Table to find executives there",
    },
    "triageStagePage.tickUpToToFind": {
      kind: "description",
      area: "Stage page",
      text: "Tick up to {companies} to find executives there",
    },
    "triageStagePage.findExecutivesWorksOnAt": {
      kind: "description",
      area: "Stage page",
      text: "Find executives works on {companies} at most — {tickedCompaniesCount} are ticked",
    },
    "triageStagePage.andRemovedFromThisMandateToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} and {executives} removed from this mandate",
    },
    "triageStagePage.removedFromThisMandateToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} removed from this mandate",
    },
    "triageStagePage.downloadingTheConsentRegisterForToast": {
      kind: "toast",
      area: "Stage page",
      text: "Downloading the consent register for {positionTitle} as a CSV — recorded in the audit log",
    },
    "triageStagePage.fullnameAndCompanynameRemovedFromThisMandateToast": {
      kind: "toast",
      area: "Stage page",
      text: "{fullName} and {companyName} removed from this mandate",
    },
    "triageStagePage.fullnameRemovedFromThisMandateToast": {
      kind: "toast",
      area: "Stage page",
      text: "{fullName} removed from this mandate",
    },
    "triageStagePage.markedNoExecutiveFoundToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName}: marked no executive found",
    },
    "triageStagePage.fromTheExecutiveYouTickedOn": {
      kind: "description",
      area: "Stage page",
      text: "From the executive you ticked on the pipeline",
    },
    "triageStagePage.fromTheExecutivesYouTickedOn": {
      kind: "description",
      area: "Stage page",
      text: "From the {count} executives you ticked on the pipeline",
    },
    "triageStagePage.fromTheExecutiveYouTickedOnLabel": {
      kind: "description",
      area: "Stage page",
      text: "From the executive you ticked on {label}",
    },
    "triageStagePage.fromTheExecutivesYouTickedOnLabel": {
      kind: "description",
      area: "Stage page",
      text: "From the {count} executives you ticked on {label}",
    },
    "triageStagePage.addToSequenceFromTable": {
      kind: "description",
      area: "Stage page",
      text: "Add to sequence from Table or Pipeline",
    },
    "triageStagePage.tickExecutivesOnTheBoard": {
      kind: "description",
      area: "Stage page",
      text: "Tick executives on the board first",
    },
    "triageStagePage.theTickedRowsHaveNo": {
      kind: "description",
      area: "Stage page",
      text: "The ticked rows have no executives yet",
    },
    "triageStagePage.tickExecutivesFirst": {
      kind: "description",
      area: "Stage page",
      text: "Tick executives first",
    },
    "triageStagePage.thisPositionsOwnFields": {
      kind: "description",
      area: "Stage page",
      text: "This position's own fields",
    },
    "triageStagePage.csvOrExcelCompaniesAnd": {
      kind: "description",
      area: "Stage page",
      text: "CSV or Excel · companies and people",
    },
    "triageStagePage.thisStageAsSearched": {
      kind: "description",
      area: "Stage page",
      text: "This stage, as searched",
    },
    "triageStagePage.everyRowOfThisStage": {
      kind: "description",
      area: "Stage page",
      text: "Every row of this stage",
    },
    "triageStagePage.everyAnswerAndItsProof": {
      kind: "help",
      area: "Stage page",
      text: "Every answer and its proof for this position · CSV",
    },
    "triageStagePage.eachPersonsConsentAnswerAnd": {
      kind: "help",
      area: "Stage page",
      text: "Each person's consent answer and its proof · CSV",
    },
    "triageStagePage.noCompaniesMatchThatSearch": {
      kind: "empty-state",
      area: "Stage page",
      text: "No companies match that search.",
    },
    "triageStagePage.thisStageIsLargerThan": {
      kind: "description",
      area: "Stage page",
      text: "This stage is larger than one read can sort, so not every company or executive is listed. Search or filter to narrow it.",
    },
    "removeCompanyDialog.removingIsNotRememberedDecline": {
      kind: "dialog",
      area: "Remove company dialog",
      text: "Removing is not remembered, so a later bulk add from Strategy could bring it back. To keep it out, decline it instead.",
    },
    "removeCompanyDialog.removingIsNotRemembered": {
      kind: "dialog",
      area: "Remove company dialog",
      text: "Removing is not remembered, so a later bulk add from Strategy could bring it back.",
    },
    "bulkRemoveCompaniesDialog.thisRemovesFromThisMandate": {
      kind: "dialog",
      area: "Remove ticked companies dialog",
      text: "This removes {companies} from this mandate — the stage each reached and your team's notes on them go with them.",
    },
    "bulkRemoveCompaniesDialog.everyoneMappedThereGoesToo": {
      kind: "dialog",
      area: "Remove ticked companies dialog",
      text: "Everyone mapped at them, {executives}, is removed from this position too. They stay on the Candidates page with their notes and history.",
    },
    "bulkRemoveCompaniesDialog.theCompaniesThemselvesAreNot": {
      kind: "dialog",
      area: "Remove ticked companies dialog",
      text: "The companies themselves are not deleted. They stay in the market, findable on Strategy, and untouched for every other mandate.",
    },
    "bulkRemoveCompaniesDialog.removingIsNotRememberedDecline": {
      kind: "dialog",
      area: "Remove ticked companies dialog",
      text: "Removing is not remembered, so a later bulk add from Strategy could bring them back. To keep them out, decline them instead.",
    },
    "bulkRemoveCompaniesDialog.removingIsNotRemembered": {
      kind: "dialog",
      area: "Remove ticked companies dialog",
      text: "Removing is not remembered, so a later bulk add from Strategy could bring them back.",
    },
    "bulkCompaniesDialog.couldNotCountExecutives": {
      kind: "error",
      area: "Ticked companies dialogs",
      text: "We could not count the executives at these companies, so nothing can go ahead yet. Close this and try again.",
    },
    "bulkDeclineCompaniesDialog.everyoneMappedThereIsDeclined": {
      kind: "dialog",
      area: "Decline ticked companies dialog",
      text: "Everyone mapped at them, {executives}, is declined with them.",
    },
    "bulkDeclineCompaniesDialog.backToUniverseBringsThem": {
      kind: "dialog",
      area: "Decline ticked companies dialog",
      text: "Back to universe brings the companies and everyone at them back.",
    },
    "triageStagePage.tickedCompaniesRemovedToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companies} removed from this mandate",
    },
    "triageStagePage.tickedCompaniesAndExecutivesRemovedToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companies} and {executives} removed from this mandate",
    },
    "triageStagePage.tickedCompaniesMovedToDeclinedToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companies} moved to declined",
    },
    "triageStagePage.tickedCompaniesMovedToUniverseToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companies} moved to the universe",
    },
    "triageStagePage.companyMovedToUniverseToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} moved to the universe",
    },
    "triageStagePage.companyAndExecutivesMovedToUniverseToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} and {executives} moved to the universe",
    },
    "triageStagePage.executiveMovedToUniverseToast": {
      kind: "toast",
      area: "Stage page",
      text: "{fullName} moved to the universe",
    },
    "triageStagePage.companyMovedToShortlistToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} moved to the shortlist",
    },
    "triageStagePage.companyAndExecutivesMovedToShortlistToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} and {executives} moved to the shortlist",
    },
    "triageStagePage.executiveMovedToShortlistToast": {
      kind: "toast",
      area: "Stage page",
      text: "{fullName} moved to the shortlist",
    },
    "triageStagePage.companyMovedToDeclinedToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} moved to declined",
    },
    "triageStagePage.companyAndExecutivesMovedToDeclinedToast": {
      kind: "toast",
      area: "Stage page",
      text: "{companyName} and {executives} moved to declined",
    },
    "triageStagePage.executiveMovedToDeclinedToast": {
      kind: "toast",
      area: "Stage page",
      text: "{fullName} moved to declined",
    },
  },
);
