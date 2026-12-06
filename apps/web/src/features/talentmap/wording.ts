import { defineWording } from "../../lib/wording/wording";

/** The Talent map screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const talentMapWording = defineWording(
  "talentMap",
  { page: "Talent map" },
  {
    "talentMapGlobe.arialUnicodeMsRegular": {
      kind: "description",
      area: "Talent map globe",
      text: "Arial Unicode MS Regular",
    },
    "talentMapView.nothingMatchesThatSearch": {
      kind: "description",
      area: "Talent map view",
      text: "Nothing matches that search.",
    },
    "talentMapView.nothingMappedYet": { kind: "description", area: "Talent map view", text: "Nothing mapped yet." },
    "talentMapView.withoutALocationOnThe": {
      kind: "description",
      area: "Talent map view",
      text: "{unlocated} without a location on the map.",
    },
    "talentMapView.showingOfCompaniesAndOf": {
      kind: "description",
      area: "Talent map view",
      text: "Showing {companiesCount} of {totalCompanies} companies and {candidatesCount} of {totalCandidates} executives.",
    },
    "talentMapView.theMappingCouldNotBe": {
      kind: "empty-state",
      area: "Talent map view",
      text: "The mapping could not be read. Switch back to the table, or try again in a moment.",
    },
    "talentMapView.theMapNeedsWebglWhich": {
      kind: "empty-state",
      area: "Talent map view",
      text: "The map needs WebGL, which this browser has turned off or does not support. The table shows the same mapping.",
    },
    "talentMapView.nothingToPlaceOnThe": {
      kind: "empty-state",
      area: "Talent map view",
      text: "Nothing to place on the map yet",
    },
    "talentMapView.ofTheMandatesRowsHave": {
      kind: "description",
      area: "Talent map view",
      text: "{unlocated} of the mandate's rows have no city or country the map can use.",
    },
    "talentMapView.addACompanyWithA": {
      kind: "description",
      area: "Talent map view",
      text: "Add a company with a city or country and it will appear here.",
    },
  },
);
