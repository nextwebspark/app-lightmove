import { defineWording } from "../../lib/wording/wording";

/** The Strategy screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const strategyWording = defineWording(
  "strategy",
  { page: "Strategy" },
  {
    "companyResultsTable.thatListCouldNotBe": {
      kind: "error",
      area: "Company results table",
      text: "That list could not be loaded. Refresh, or check you still have access.",
    },
    "companyResultsTable.noCompaniesMatchThisFilter": {
      kind: "empty-state",
      area: "Company results table",
      text: "No companies match this filter. Widen it, or reset an accordion.",
    },
    "companySearchCombobox.noCompaniesFound": {
      kind: "description",
      area: "Company search combobox",
      text: "No companies found.",
    },
    "facetsUnavailable.theseCountsAreNotAvailable": {
      kind: "description",
      area: "Facets unavailable",
      text: "These counts are not available to you. The results beside this rail are unaffected.",
    },
    "industryFilter.noIndustryMatchesThat": {
      kind: "description",
      area: "Industry filter",
      text: "No industry matches that.",
    },
    "industryFilter.basedOnYourSelection": {
      kind: "description",
      area: "Industry filter",
      text: "Based on your selection",
    },
    "keywordFilter.noKeywordMatchesThat": {
      kind: "description",
      area: "Keyword filter",
      text: "No keyword matches that.",
    },
    "keywordFilter.typeAtLeastTwoLetters": {
      kind: "description",
      area: "Keyword filter",
      text: "Type at least two letters to search the universe's keywords.",
    },
    "keywordFilter.aCompanyCarryingAnyOne": {
      kind: "description",
      area: "Keyword filter",
      text: "A company carrying any one of these keywords matches.",
    },
    "offLimitsFilter.companiesAddedHereWillBe": {
      kind: "description",
      area: "Off limits filter",
      text: "Companies added here will be completely excluded from your active search results.",
    },
    "offLimitsFilter.nothingExcludedYet": {
      kind: "description",
      area: "Off limits filter",
      text: "Nothing excluded yet.",
    },
    "rangeFilter.theMinimumIsAboveThe": {
      kind: "description",
      area: "Range filter",
      text: "The minimum is above the maximum, so this range is not applied.",
    },
    "saveSearchMenu.youHaveNotSavedA": {
      kind: "description",
      area: "Save search menu",
      text: "You have not saved a search on this mandate yet.",
    },
    "saveSearchMenu.nothingSharedWithTheMandate": {
      kind: "description",
      area: "Save search menu",
      text: "Nothing shared with the mandate yet.",
    },
    "savedSearchRow.someoneOnTheTeam": { kind: "description", area: "Saved search row", text: "Someone on the team" },
    "peopleFilterSidebar.aCompanyPickedHereIs": {
      kind: "description",
      area: "People filter sidebar",
      text: "A company picked here is matched by its website, which is surer than its name.",
    },
    "peopleFilterSidebar.companiesThisMandateAlreadyRuled": {
      kind: "description",
      area: "People filter sidebar",
      text: "Companies this mandate already ruled out are always left out.",
    },
    "peopleFilterSidebar.yearsInCurrentRole": {
      kind: "description",
      area: "People filter sidebar",
      text: "Years in current role",
    },
    "peopleFilterSidebar.notWithChangedJobsIn": {
      kind: "description",
      area: "People filter sidebar",
      text: "Not with “Changed jobs in the last 3 months” — ContactOut takes one or the other.",
    },
    "peopleFilterSidebar.totalYearsOfExperience": {
      kind: "description",
      area: "People filter sidebar",
      text: "Total years of experience",
    },
    "peopleFilterSidebar.keywordAnywhereOnTheProfile": {
      kind: "description",
      area: "People filter sidebar",
      text: "Keyword anywhere on the profile",
    },
    "peopleFilterSidebar.onlyPeopleContactoutHoldsOne": {
      kind: "description",
      area: "People filter sidebar",
      text: "Only people ContactOut holds one for. Nothing is revealed or bought by it.",
    },
    "peopleFilterSidebar.peopleSearchIsntSwitchedOn": {
      kind: "description",
      area: "People filter sidebar",
      text: "People search isn't switched on for your workspace. Contact Uncava support to turn it on.",
    },
    "peopleFilterSidebar.addAFilterToCount": {
      kind: "description",
      area: "People filter sidebar",
      text: "Add a filter to count who matches.",
    },
    "personPreviewDrawer.noEmployerOrLocationRecorded": {
      kind: "description",
      area: "Person preview drawer",
      text: "No employer or location recorded",
    },
    "personPreviewDrawer.alreadyMappedInThisMandate": {
      kind: "description",
      area: "Person preview drawer",
      text: "Already mapped in this mandate.",
    },
    "personPreviewDrawer.addThemToTheMandate": {
      kind: "description",
      area: "Person preview drawer",
      text: "{availability} Add them to the mandate to find it.",
    },
    "personPreviewDrawer.theirContactsCouldNotBe": {
      kind: "description",
      area: "Person preview drawer",
      text: "Their contacts could not be loaded.",
    },
    "personPreviewDrawer.loadingContacts": {
      kind: "description",
      area: "Person preview drawer",
      text: "Loading contacts…",
    },
    "personPreviewDrawer.contactoutHasForThisPerson": {
      kind: "description",
      area: "Person preview drawer",
      text: "ContactOut has {listed} for this person.",
    },
    "personResultsTable.thosePeopleCouldNotBe": {
      kind: "error",
      area: "Person results table",
      text: "Those people could not be loaded.",
    },
    "personResultsTable.nobodyMatched": { kind: "empty-state", area: "Person results table", text: "Nobody matched." },
    "peopleStrategyEditor.personAddedToToast": {
      kind: "toast",
      area: "People strategy editor",
      text: "{added} person added to {label}",
    },
    "peopleStrategyEditor.peopleAddedToToast": {
      kind: "toast",
      area: "People strategy editor",
      text: "{added} people added to {label}",
    },
    "peopleStrategyEditor.atACompanyAlreadyAtToast": {
      kind: "toast",
      area: "People strategy editor",
      text: ", {elsewhere} at a company already at another stage",
    },
    "peopleStrategyEditor.alreadyInThisMandateToast": {
      kind: "toast",
      area: "People strategy editor",
      text: ", {skipped} already in this mandate",
    },
    "peopleStrategyEditor.needAFreshSearchToast": {
      kind: "toast",
      area: "People strategy editor",
      text: ", {unavailable} need a fresh search",
    },
    "peopleStrategyEditor.searchSavedToast": { kind: "toast", area: "People strategy editor", text: "Search saved" },
    "peopleStrategyEditor.updatedToast": { kind: "toast", area: "People strategy editor", text: "{name} updated" },
    "peopleStrategyEditor.searchDeletedToast": {
      kind: "toast",
      area: "People strategy editor",
      text: "Search deleted",
    },
    "peopleStrategyEditor.thisMandatesSearchCouldNot": {
      kind: "description",
      area: "People strategy editor",
      text: "This mandate’s search could not be loaded.",
    },
    "peopleStrategyEditor.searchANameAboveOr": {
      kind: "empty-state",
      area: "People strategy editor",
      text: "Search a name above or build a filter on the left — the count follows every change.",
    },
    "peopleStrategyEditor.pressSearchToBringIn": {
      kind: "empty-state",
      area: "People strategy editor",
      text: "Press Search to bring in the top 25.",
    },
    "peopleStrategyEditor.loosenTheFilterAndSearch": {
      kind: "empty-state",
      area: "People strategy editor",
      text: "Loosen the filter and search again.",
    },
    "strategyPage.searchSavedToast": { kind: "toast", area: "Strategy page", text: "Search saved" },
    "strategyPage.updatedToast": { kind: "toast", area: "Strategy page", text: "{name} updated" },
    "strategyPage.searchDeletedToast": { kind: "toast", area: "Strategy page", text: "Search deleted" },
    "strategyPage.isOffLimitsForThisToast": {
      kind: "toast",
      area: "Strategy page",
      text: "{companyName} is off-limits for this mandate",
    },
    "strategyPage.addedToToast": { kind: "toast", area: "Strategy page", text: "{companyName} added to {label}" },
    "strategyPage.isAlreadyInThisMandateToast": {
      kind: "toast",
      area: "Strategy page",
      text: "{companyName} is already in this mandate, at {label}",
    },
    "strategyPage.companynameIsAlreadyInThisMandateToast": {
      kind: "toast",
      area: "Strategy page",
      text: "{companyName} is already in this mandate",
    },
    "strategyPage.companyMovedToToast": {
      kind: "toast",
      area: "Strategy page",
      text: "{added} company moved to {label}",
    },
    "strategyPage.companiesMovedToToast": {
      kind: "toast",
      area: "Strategy page",
      text: "{added} companies moved to {label}",
    },
    "strategyPage.alreadyInThisMandateToast": {
      kind: "toast",
      area: "Strategy page",
      text: ", {skipped} already in this mandate",
    },
    "strategyPage.thisMandatesSearchCouldNot": {
      kind: "description",
      area: "Strategy page",
      text: "This mandate’s search could not be loaded.",
    },
  },
);
