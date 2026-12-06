import { defineWording } from "../../lib/wording/wording";

/** The Position brief screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const briefWording = defineWording(
  "brief",
  { page: "Position brief" },
  {
    "competencyTable.noCompetenciesYet": {
      kind: "empty-state",
      area: "Competency table",
      text: "No competencies yet.",
    },
    "documentCard.readOnceToFillThe": {
      kind: "help",
      area: "Document card",
      text: "Read once to fill the brief, then kept with the mandate.",
    },
    "idealProfileField.describeTheIdealProfileThe": {
      kind: "description",
      area: "Ideal profile field",
      text: "Describe the ideal profile — the person this mandate is looking for.",
    },
    "packageSummary.totalTargetAnnualPackage": {
      kind: "description",
      area: "Package summary",
      text: "Total target annual package",
    },
    "provenanceMarker.readFrom": { kind: "description", area: "Provenance marker", text: "Read from {fileName}" },
    "provenanceMarker.readFromTheDocument": {
      kind: "description",
      area: "Provenance marker",
      text: "Read from the document",
    },
    "reportingStep.dragToArrangeHoverA": {
      kind: "description",
      area: "Reporting step",
      text: "Drag to arrange · Hover a seat to add or remove · Drag a handle to re-parent",
    },
    "reviewStep.whatACompleteBriefStates": {
      kind: "description",
      area: "Review step",
      text: "What a complete brief states, so a client reads a position and not a draft.",
    },
    "roleBriefStep.giveTheRoleATitle": {
      kind: "description",
      area: "Role brief step",
      text: "Give the role a title. Nothing on this step saves until it has one.",
    },
    "steps.theRoleHasNoTitle": { kind: "description", area: "Steps", text: "The role has no title yet." },
    "steps.noLocationYetNameThe": {
      kind: "empty-state",
      area: "Steps",
      text: "No location yet — name the city or the country.",
    },
    "steps.nobodyIsNamedAsThe": { kind: "description", area: "Steps", text: "Nobody is named as the manager yet." },
    "steps.noDirectReportsDrawnYet": { kind: "empty-state", area: "Steps", text: "No direct reports drawn yet." },
    "steps.noBaseSalaryBandYet": { kind: "empty-state", area: "Steps", text: "No base salary band yet." },
    "steps.allowancesNotFullyQuantifiedGive": {
      kind: "description",
      area: "Steps",
      text: "Allowances not fully quantified — give every benefit a figure.",
    },
    "steps.technicalWeightsTotalNot": {
      kind: "description",
      area: "Steps",
      text: "Technical weights total {technical}%, not 100%.",
    },
    "steps.behaviouralWeightsTotalNot": {
      kind: "description",
      area: "Steps",
      text: "Behavioural weights total {behavioural}%, not 100%.",
    },
    "positionPage.theRoleAsTheSearch": {
      kind: "description",
      area: "Position page",
      text: "The role as the search team has briefed it.",
    },
    "positionPage.briefDraftedFromTheTemplateToast": {
      kind: "toast",
      area: "Position page",
      text: "Brief drafted from the {title} template.",
    },
    "positionPage.positionProfilePublishedToast": {
      kind: "toast",
      area: "Position page",
      text: "Position profile published",
    },
    "positionPage.publicationWithdrawnToast": { kind: "toast", area: "Position page", text: "Publication withdrawn" },
    "positionPage.changesPublishedToast": { kind: "toast", area: "Position page", text: "Changes published" },
    "positionPage.draftSavedToast": { kind: "toast", area: "Position page", text: "Draft saved" },
    "positionPage.someReportingLinesDidntFitToast": {
      kind: "toast",
      area: "Position page",
      text: "{summary} — some reporting lines didn't fit because {reason}.",
    },
    "positionPage.reportingLinesFromDidntFitToast": {
      kind: "toast",
      area: "Position page",
      text: "Reporting lines from {fileName} didn't fit because {reason}.",
    },
    "positionPage.nothingNewToReadFromToast": {
      kind: "toast",
      area: "Position page",
      text: "Nothing new to read from this document",
    },
    "positionPage.thatFileIsTooLargeToast": {
      kind: "toast",
      area: "Position page",
      text: "That file is too large. Attach one under 10 MB.",
    },
    "positionPage.theTemplatesResponsibilitiesReportingLine": {
      kind: "dialog",
      area: "Position page",
      text: "The template’s responsibilities, reporting line, competencies and benefits replace the brief’s, and every field it fills in is overwritten. What it leaves blank, your own criteria and priorities, and the salary band stay as they are.",
    },
    "positionPage.theBriefGoesBackTo": {
      kind: "dialog",
      area: "Position page",
      text: "The brief goes back to a draft, and the date it was published on is cleared. Publishing again stamps today’s date.",
    },
    "positionPage.couldntReadFromTheRest": {
      kind: "description",
      area: "Position page",
      text: "Couldn't read {list} from {fileName}. The rest was filled.",
    },
    "positionPage.couldntReadFromTheRestWas": {
      kind: "description",
      area: "Position page",
      text: "Couldn't read {list} from {fileName}. The rest was read, with nothing new in it.",
    },
    "positionPage.theDocumentReaderCouldntBe": {
      kind: "description",
      area: "Position page",
      text: "The document reader couldn't be reached, so nothing was filled. Try again in a moment.",
    },
    "positionPage.nothingCouldBeReadFrom": {
      kind: "description",
      area: "Position page",
      text: "Nothing could be read from {fileName} — check it is the position description.",
    },
  },
);
