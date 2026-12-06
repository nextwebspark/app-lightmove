import { defineWording } from "../../lib/wording/wording";

/** The Sourcing screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const sourcingWording = defineWording(
  "sourcing",
  { page: "Sourcing" },
  {
    "companyResults.matchToBuyAlreadyOn": {
      kind: "description",
      area: "Company results",
      text: "{match} match · {toBuy} to buy · {onFile} already on file",
    },
    "companyResults.leftOutOfThisSearch": {
      kind: "description",
      area: "Company results",
      text: "Left out of this search",
    },
    "companyResults.resultsExpiredSearchAgain": {
      kind: "description",
      area: "Company results",
      text: "Results expired — search again",
    },
    "companyResults.profileIndexHereMentionThe": {
      kind: "description",
      area: "Company results",
      text: "Profile index — {indexFound} here mention the function; {titleChecks} with no title checked free by name; listed only where a title or a check places them in the role",
    },
    "companyResults.nobodyHereHasTheseTitle": {
      kind: "description",
      area: "Company results",
      text: "Nobody here has these title words at these levels where the role is.",
    },
    "companyResults.somebodyWasFoundButNobody": {
      kind: "description",
      area: "Company results",
      text: "Somebody was found, but nobody whose current title fits the role.",
    },
    "findExecutivesPanel.addedAtInUniverseFrom": {
      kind: "dialog",
      area: "Find executives panel",
      text: "Added at In universe from the profiles already read",
    },
    "findExecutivesPanel.tickPeopleToAddThem": {
      kind: "dialog",
      area: "Find executives panel",
      text: "Tick people to add them",
    },
    "findExecutivesPanel.foundNobodyWhoFits": {
      kind: "dialog",
      area: "Find executives panel",
      text: "{companies} found nobody who fits.",
    },
    "findExecutivesPanel.lastSearchFitProfilesBought": {
      kind: "dialog",
      area: "Find executives panel",
      text: "Last search: {people} fit · {profilesBought} profiles bought · {profilesCached} read again free",
    },
    "profilePane.titleNotOnRecord": { kind: "description", area: "Profile pane", text: "Title not on record" },
    "profilePane.aWorkEmailAndA": {
      kind: "description",
      area: "Profile pane",
      text: "A work email and a phone can be found once added.",
    },
    "searchBar.aTitleHoldingOneOf": {
      kind: "help",
      area: "Search bar",
      text: "A title holding one of these is never bought and reads as not fitting the role.",
    },
    "searchBar.theBriefHasChangedSince": {
      kind: "description",
      area: "Search bar",
      text: "The brief has changed since this search was drafted",
    },
    "searchBar.fromTheRoleTitle": { kind: "description", area: "Search bar", text: "From the role title" },
    "searchBar.suggestedFromTheBrief": { kind: "description", area: "Search bar", text: "Suggested from the brief" },
    "searchBar.countsArePeopleAtWith": {
      kind: "description",
      area: "Search bar",
      text: "Counts are people at {companies} with your title words. Counting is free.",
    },
    "searchBar.wordsAtMostBesidesC": {
      kind: "description",
      area: "Search bar",
      text: "{maxTerms} words at most, besides C-suite titles such as CFO.",
    },
    "searchBar.enterAddsAWordA": {
      kind: "description",
      area: "Search bar",
      text: "Enter adds a word. A C-suite title such as CFO is searched on its own; any other word with a level.",
    },
    "searchBar.suggestedForThisRole": { kind: "description", area: "Search bar", text: "Suggested for this role" },
    "searchBar.eachCountIsHowMany": {
      kind: "description",
      area: "Search bar",
      text: "Each count is how many people at these companies hold that word and one of your levels in their current title.",
    },
    "searchBar.wordsAtMost": { kind: "description", area: "Search bar", text: "{hint} {max} words at most." },
    "searchBar.wherePeopleMayLive": { kind: "description", area: "Search bar", text: "Where people may live" },
    "searchBar.eachCompanysOwnCountryIs": {
      kind: "description",
      area: "Search bar",
      text: "Each company's own country is searched too. With no country, people are searched anywhere.",
    },
    "searchBar.noLinkedinPageAddIt": {
      kind: "description",
      area: "Search bar",
      text: "— no LinkedIn page; add it with Edit company",
    },
    "searchBar.profilesBoughtPerCompany": {
      kind: "description",
      area: "Search bar",
      text: "Profiles bought per company",
    },
    "searchBar.aCreditAProfileThe": {
      kind: "description",
      area: "Search bar",
      text: "A credit a profile, the role's own level first. People already on file come back free.",
    },
    "searchStatus.couldntDraftTheSearchFrom": {
      kind: "description",
      area: "Search status",
      text: "Couldn't draft the search from the brief",
    },
    "searchStatus.countingWhoMatchesAtEach": {
      kind: "description",
      area: "Search status",
      text: "Counting who matches at each company",
    },
    "searchStatus.searchingOfDone": {
      kind: "description",
      area: "Search status",
      text: "Searching · {companiesDone} of {companiesTotal} done",
    },
    "searchStatus.countingIsFreeSearchBuys": {
      kind: "description",
      area: "Search status",
      text: "Counting is free · Search buys at most {perCompany} profiles a company",
    },
    "searchProgress.checkingTitlesOf": {
      kind: "description",
      area: "Search progress",
      text: "Checking titles · {done} of {total}",
    },
    "searchProgress.checkingTitles": { kind: "description", area: "Search progress", text: "Checking titles…" },
    "searchProgress.readingConfirmedProfilesOf": {
      kind: "description",
      area: "Search progress",
      text: "Reading confirmed profiles · {done} of {total}",
    },
    "searchProgress.readingConfirmedProfiles": {
      kind: "description",
      area: "Search progress",
      text: "Reading confirmed profiles…",
    },
    "searchProgress.lookingForPeopleInThe": {
      kind: "description",
      area: "Search progress",
      text: "Looking for people in the role…",
    },
    "searchProgress.usuallyAMinuteOrTwo": {
      kind: "description",
      area: "Search progress",
      text: "Usually a minute or two",
    },
    "useSourcingRun.uncavaLostTrackOfThis": {
      kind: "description",
      area: "Sourcing run",
      text: "Uncava lost track of this search",
    },
    "useSourcingRun.foundAtOpenFindExecutivesToast": {
      kind: "toast",
      area: "Sourcing run",
      text: "{people} found at {companies} — open Find executives to review",
    },
    "useSourcingRun.nobodyWhoFitsWasFoundToast": {
      kind: "toast",
      area: "Sourcing run",
      text: "Nobody who fits was found at {companies}",
    },
    "useSourcingRun.searchStoppedFoundBeforeItToast": {
      kind: "toast",
      area: "Sourcing run",
      text: "Search stopped — {people} found before it did",
    },
    "useSuggestions.addedToInUniverse": {
      kind: "description",
      area: "Suggestions",
      text: "Added {people} to In universe",
    },
    "useSuggestions.nobodyWasAdded": { kind: "description", area: "Suggestions", text: "Nobody was added" },
    "useSuggestions.alreadyOnThisPosition": {
      kind: "description",
      area: "Suggestions",
      text: "{alreadyOnPosition} already on this position",
    },
    "useSuggestions.expiredSearchAgain": {
      kind: "description",
      area: "Suggestions",
      text: "{expired} expired — search again",
    },
    "useSuggestions.onTheSuppressionListOr": {
      kind: "description",
      area: "Suggestions",
      text: "{withheld} on the suppression list or restricted",
    },
  },
);
