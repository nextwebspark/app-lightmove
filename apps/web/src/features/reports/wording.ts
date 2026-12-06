import { defineWording } from "../../lib/wording/wording";

/** The Reports screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const reportsWording = defineWording(
  "reports",
  { page: "Reports" },
  {
    "hubDrawer.executivesOfLocatedTalent": {
      kind: "description",
      area: "Hub drawer",
      text: "{count} executives · {share}% of located talent",
    },
    "marketSliceDrawer.isInScopeButHas": {
      kind: "description",
      area: "Market slice drawer",
      text: "{sector} · {level} is in scope but has not produced an executive. Worth a targeted pass on {sector2} companies at this level before assuming the market is genuinely empty here.",
    },
    "marketSliceDrawer.noEmployerOnFile": {
      kind: "description",
      area: "Market slice drawer",
      text: "No employer on file",
    },
    "rankingTable.tickOneMoreToCompare": {
      kind: "description",
      area: "Ranking table",
      text: "{fullName} · tick one more to compare",
    },
    "rankingTable.tickTwoCandidatesToCompare": {
      kind: "description",
      area: "Ranking table",
      text: "Tick two candidates to compare them",
    },
    "rankingTable.theRankingCouldNotBe": {
      kind: "error",
      area: "Ranking table",
      text: "The ranking could not be loaded.",
    },
    "rankingTable.noCandidateMatchesTheseFilters": {
      kind: "empty-state",
      area: "Ranking table",
      text: "No candidate matches these filters.",
    },
    "rankingTable.bothLevelsOfWeightingAre": {
      kind: "description",
      area: "Ranking table",
      text: "Both levels of weighting are applied together. Score shifts use unrounded totals; assessment scores are unchanged. Equal totals order a reviewed assessment first, then the one with more scored.",
    },
    "rankingWeighting.overallTechnicalBehavioural": {
      kind: "description",
      area: "Ranking weighting",
      text: "Overall = 10 × ({technical}% × Technical + {behavioural}% × Behavioural)",
    },
    "rankingWeighting.theBriefScoresOneGroup": {
      kind: "description",
      area: "Ranking weighting",
      text: "The brief scores one group of competencies, so the split moves nothing.",
    },
    "researcherPerformanceCard.researcherPerformanceCouldNotBe": {
      kind: "description",
      area: "Researcher performance card",
      text: "Researcher performance could not be loaded. Reload the page to try again.",
    },
    "researcherPerformanceCard.noCompanyOfTheUniverse": {
      kind: "empty-state",
      area: "Researcher performance card",
      text: "No company of the universe has an executive mapped yet.",
    },
    "researcherPerformanceCard.nobodyOnTheTeamHas": {
      kind: "description",
      area: "Researcher performance card",
      text: "Nobody on the team has filed an executive yet.",
    },
    "researcherPerformanceCard.theMostMappedOfCovered": {
      kind: "description",
      area: "Researcher performance card",
      text: "The {companiesCount} most-mapped of {total} covered companies.",
    },
    "researcherPerformanceCard.theStartDateMustBe": {
      kind: "description",
      area: "Researcher performance card",
      text: "The start date must be on or before the end date.",
    },
    "saveScenarioDialog.sharedWithEveryoneOnThis": {
      kind: "description",
      area: "Save scenario dialog",
      text: "Shared with everyone on this position. The brief's weights are unchanged.",
    },
    "saveScenarioDialog.asTheBrief": { kind: "dialog", area: "Save scenario dialog", text: "As the brief" },
    "saveScenarioDialog.changedFromTheBrief": {
      kind: "dialog",
      area: "Save scenario dialog",
      text: "{changedCount} changed from the brief",
    },
    "saveScenarioDialog.thisWeightingIsTheBriefs": {
      kind: "dialog",
      area: "Save scenario dialog",
      text: "This weighting is the brief's own, so saving clears the team's saved scenario and everyone sees the agreed baseline.",
    },
    "sectorTreemap.noCompanyOfTheUniverse": {
      kind: "empty-state",
      area: "Sector treemap",
      text: "No company of the universe has a sector on file yet.",
    },
    "shortlistComparison.competencyStrengthsFirstPrioritiesAnd": {
      kind: "description",
      area: "Shortlist comparison",
      text: "Competency strengths first. Priorities and decision checks below.",
    },
    "shortlistComparison.inScenarioBaseline": {
      kind: "description",
      area: "Shortlist comparison",
      text: "#{rank} in scenario · {wholeNumber} baseline",
    },
    "shortlistComparison.weightingChangesInfluenceNotAssessed": {
      kind: "description",
      area: "Shortlist comparison",
      text: "Weighting changes influence, not assessed ability",
    },
    "teamDrawers.nothingFiledInThisRange": {
      kind: "description",
      area: "Team drawers",
      text: "Nothing filed in this range.",
    },
    "useRankingScenario.scenarioSavedBaselineUnchangedToast": {
      kind: "toast",
      area: "Ranking scenario",
      text: "Scenario saved · baseline unchanged",
    },
    "useRankingScenario.scenarioClearedBackToTheToast": {
      kind: "toast",
      area: "Ranking scenario",
      text: "Scenario cleared · back to the agreed baseline",
    },
    "reportsPage.youMayNoLongerHave": {
      kind: "description",
      area: "Reports page",
      text: "You may no longer have access to this mandate, or the request failed. Reload the page, and ask the project lead if it keeps happening.",
    },
    "diversitySection.whatDoesTheMappedTalent": {
      kind: "description",
      area: "Diversity section",
      text: "What does the mapped talent pool actually look like?",
    },
    "diversitySection.recordedHeldBackSoNo": {
      kind: "description",
      area: "Diversity section",
      text: "{heldBack} recorded, held back so no one is identifiable",
    },
    "diversitySection.noGenderRecordedYet": {
      kind: "empty-state",
      area: "Diversity section",
      text: "no gender recorded yet",
    },
    "diversitySection.ofWithLocalNationalStatus": {
      kind: "description",
      area: "Diversity section",
      text: "{gcc} of {base} with local-national status confirmed · {unconfirmed} not confirmed — not counted{heldBackNote}",
    },
    "diversitySection.tooFewExecutivesHaveLocal": {
      kind: "description",
      area: "Diversity section",
      text: "Too few executives have local-national status confirmed to show without singling someone out.",
    },
    "diversitySection.nobodyOnThisMandateHas": {
      kind: "description",
      area: "Diversity section",
      text: "Nobody on this mandate has local-national status confirmed.",
    },
    "diversitySection.noNationalityRecordedOnThis": {
      kind: "empty-state",
      area: "Diversity section",
      text: "no nationality recorded on this mandate yet",
    },
    "diversitySection.tooFewNationalitiesAreRecorded": {
      kind: "description",
      area: "Diversity section",
      text: "Too few nationalities are recorded to show without singling someone out.",
    },
    "diversitySection.nobodyOnThisMandateHasA": {
      kind: "description",
      area: "Diversity section",
      text: "Nobody on this mandate has a nationality recorded.",
    },
    "diversitySection.noGenderRecordedOnThis": {
      kind: "empty-state",
      area: "Diversity section",
      text: "no gender recorded on this mandate yet",
    },
    "diversitySection.femaleOfRecordedAggregateOnly": {
      kind: "description",
      area: "Diversity section",
      text: "{femalePct}% female of {recorded} recorded · aggregate only, no individual identifiable",
    },
    "diversitySection.nobodyOnThisMandateHasAGender": {
      kind: "description",
      area: "Diversity section",
      text: "Nobody on this mandate has a gender recorded.",
    },
    "diversitySection.tooFewGendersAreRecorded": {
      kind: "description",
      area: "Diversity section",
      text: "Too few genders are recorded at any level to show without singling someone out.",
    },
    "diversitySection.everyoneWithLocalNationalStatus": {
      kind: "description",
      area: "Diversity section",
      text: "everyone with local-national status confirmed",
    },
    "diversitySection.executivesWithItConfirmed": {
      kind: "description",
      area: "Diversity section",
      text: "{level} executives with it confirmed",
    },
    "diversitySection.noExecutiveWithLocalNational": {
      kind: "empty-state",
      area: "Diversity section",
      text: "No executive with local-national status confirmed has a seniority level yet.",
    },
    "diversitySection.whereTheySitByLevel": {
      kind: "description",
      area: "Diversity section",
      text: "{requirement} — where they sit by level · one square per executive",
    },
    "marketSection.whereDoesTheUniverseActually": {
      kind: "description",
      area: "Market section",
      text: "Where does the universe actually sit?",
    },
    "marketSection.nobodyIsMappedAtBoard": {
      kind: "description",
      area: "Market section",
      text: "Nobody is mapped at Board level",
    },
    "marketSection.noExecutiveHasBothA": {
      kind: "empty-state",
      area: "Market section",
      text: "No executive has both a sector and a seniority on file yet, so the matrix has nothing to place.",
    },
    "marketSection.ofMappedExecutives": {
      kind: "description",
      area: "Market section",
      text: "{percent}% of mapped executives",
    },
    "marketSection.executivesPlacedHatchedNoExecutive": {
      kind: "description",
      area: "Market section",
      text: "{placed} executives placed · hatched = no executive identified yet · click a cell for detail",
    },
    "marketSection.noExecutiveIsMappedAt": {
      kind: "empty-state",
      area: "Market section",
      text: "No executive is mapped at a universe company yet.",
    },
    "marketSection.noExecutiveMappedAtA": {
      kind: "empty-state",
      area: "Market section",
      text: "No executive mapped at a universe company has a seniority on file yet.",
    },
    "marketSection.nobodyHasACountryOn": {
      kind: "description",
      area: "Market section",
      text: "Nobody has a country on file yet.",
    },
    "progressSection.areWeGoingToHit": {
      kind: "description",
      area: "Progress section",
      text: "Are we going to hit the deadline?",
    },
    "progressSection.ofTheScopedUniverse": {
      kind: "description",
      area: "Progress section",
      text: "{percent}% of the scoped universe",
    },
    "rankingSection.youMayNoLongerHave": {
      kind: "description",
      area: "Ranking section",
      text: "You may no longer have access to this position, or the request failed. Reload the page, and ask the lead if it keeps happening.",
    },
    "rankingSection.mappedNoneAssessedYetScore": {
      kind: "description",
      area: "Ranking section",
      text: "{mappedCount} mapped · none assessed yet. Score candidates in their drawer's Assessment tab to rank them here.",
    },
    "rankingSection.onlyTheBestScoredAt": {
      kind: "description",
      area: "Ranking section",
      text: "Only the {candidatesCount} best-scored at the baseline are listed.",
    },
    "rankingSection.tickTwoCandidatesInThe": {
      kind: "description",
      area: "Ranking section",
      text: "Tick two candidates in the ranking to compare them side by side.",
    },
    "rankingSection.decisionSupportNotAnAutomated": {
      kind: "description",
      area: "Ranking section",
      text: "Decision support, not an automated hiring decision",
    },
    "rankingSection.showingTheAgreedBaseline": {
      kind: "description",
      area: "Ranking section",
      text: "Showing the agreed baseline",
    },
    "rankingSection.agreedBaselineUnchanged": {
      kind: "description",
      area: "Ranking section",
      text: "Agreed baseline unchanged",
    },
    "rankingSection.rankUnderCurrentPrioritiesCompare": {
      kind: "description",
      area: "Ranking section",
      text: "Rank under current priorities. Compare the tradeoffs behind your shortlist.",
    },
    "rankingSection.theBriefsOwnWeights": {
      kind: "description",
      area: "Ranking section",
      text: "{splitLabel} · the brief's own weights",
    },
    "rankingSection.baselineAssessmentScoresUnchanged": {
      kind: "description",
      area: "Ranking section",
      text: "Baseline {splitLabel} · assessment scores unchanged",
    },
    "rankingSection.eachGroupYouChangeMust": {
      kind: "description",
      area: "Ranking section",
      text: "Each group you change must total 100% before the scenario can be saved.",
    },
    "rankingSection.someoneSavedThisScenarioAfter": {
      kind: "description",
      area: "Ranking section",
      text: "Someone saved this scenario after you opened it.",
    },
    "remunerationSection.areWeUnderpayingAgainstReal": {
      kind: "description",
      area: "Remuneration section",
      text: "Are we underpaying — against real evidence, not an estimate?",
    },
    "remunerationSection.ofDisclosedPackages": {
      kind: "description",
      area: "Remuneration section",
      text: "{percent}% of disclosed packages",
    },
    "remunerationSection.noBandInTheBrief": {
      kind: "description",
      area: "Remuneration section",
      text: "no band in the brief",
    },
    "remunerationSection.tryAllCountriesForA": {
      kind: "description",
      area: "Remuneration section",
      text: "Try “All countries” for a larger sample.",
    },
    "remunerationSection.stateTheCompensationBandIn": {
      kind: "description",
      area: "Remuneration section",
      text: "State the compensation band in the position brief and this chart will rank the market against it.",
    },
    "remunerationSection.ofWhoSaidNoWere": {
      kind: "description",
      area: "Remuneration section",
      text: "{notInterestedAboveBand} of {notInterested} who said no were priced above our top-of-band{scope} — the offered range is likely capping otherwise-strong candidates.",
    },
    "remunerationSection.nobodyInThisSliceHas": {
      kind: "description",
      area: "Remuneration section",
      text: "Nobody in this slice{scope} has said no yet — too few data points to read into.",
    },
    "remunerationSection.noDisclosedPackagesInThis": {
      kind: "description",
      area: "Remuneration section",
      text: "No disclosed packages in this slice.",
    },
    "remunerationSection.tooFewDisclosuresPerLocal": {
      kind: "description",
      area: "Remuneration section",
      text: "Too few disclosures per local-national group to compare reliably — shown for completeness, not as a finding.",
    },
  },
);
