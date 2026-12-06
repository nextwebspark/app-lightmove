import { defineWording } from "../../lib/wording/wording";

/** The Templates screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const templatesWording = defineWording(
  "templates",
  { page: "Templates" },
  {
    "chipListField.isAlreadyInTheList": {
      kind: "description",
      area: "Chip list field",
      text: "“{duplicate}” is already in the list.",
    },
    "competencyPanel.weightedMustTotal": {
      kind: "description",
      area: "Competency panel",
      text: "Weighted — must total 100%",
    },
    "competencyPanel.noCompetenciesYet": {
      kind: "empty-state",
      area: "Competency panel",
      text: "No competencies yet.",
    },
    "importTemplatesDialog.importedTemplateToast": {
      kind: "toast",
      area: "Import templates dialog",
      text: "Imported {written} template",
    },
    "importTemplatesDialog.importedTemplatesToast": {
      kind: "toast",
      area: "Import templates dialog",
      text: "Imported {written} templates",
    },
    "importTemplatesDialog.aiPromptCopiedPasteItToast": {
      kind: "toast",
      area: "Import templates dialog",
      text: "AI prompt copied — paste it with the schema into ChatGPT or Claude",
    },
    "importTemplatesDialog.yourBrowserWouldNotCopy": {
      kind: "error",
      area: "Import templates dialog",
      text: "Your browser would not copy to the clipboard.",
    },
    "importTemplatesDialog.exportTheCurrentTemplatesEdit": {
      kind: "dialog",
      area: "Import templates dialog",
      text: "Export the current templates, edit the file, import it back. Templates you didn't change are skipped.",
    },
    "importTemplatesDialog.giveChatgptOrClaudeThe": {
      kind: "dialog",
      area: "Import templates dialog",
      text: "Give ChatGPT or Claude the schema and the prompt, describe the role, and import what it writes.",
    },
    "importTemplatesDialog.nothingIsWrittenUntilEvery": {
      kind: "dialog",
      area: "Import templates dialog",
      text: "Nothing is written until every template in the file passes. Fix the invalid one and choose the file again.",
    },
    "templatesList.theTemplatesCouldNotBe": {
      kind: "error",
      area: "Templates list",
      text: "The templates could not be loaded. Refresh to try again.",
    },
    "templatesList.noTemplatesMatchClearThe": {
      kind: "empty-state",
      area: "Templates list",
      text: "No templates match. Clear the search or pick another filter.",
    },
    "templateDraft.giveTheTemplateATitle": {
      kind: "error",
      area: "Template draft",
      text: "Give the template a title.",
    },
    "templateDraft.technicalCompetencyWeightsMustTotal": {
      kind: "error",
      area: "Template draft",
      text: "Technical competency weights must total 100.",
    },
    "templateDraft.behaviouralCompetencyWeightsMustTotal": {
      kind: "error",
      area: "Template draft",
      text: "Behavioural competency weights must total 100.",
    },
    "templateDraft.nameEveryCompetency": {
      kind: "error",
      area: "Template draft",
      text: "Name every competency.",
    },
    "templateDraft.everyCriterionNeedsItsText": {
      kind: "error",
      area: "Template draft",
      text: "Every criterion needs its text.",
    },
    "templateDraft.nameEveryBenefit": { kind: "error", area: "Template draft", text: "Name every benefit." },
    "templateEditorPage.templateDeletedToast": {
      kind: "toast",
      area: "Template editor page",
      text: "Template deleted",
    },
    "templateEditorPage.howThePickerListsThis": {
      kind: "description",
      area: "Template editor page",
      text: "How the picker lists this template, and which role titles are drafted from it",
    },
    "templateEditorPage.aNewMandateWhoseRole": {
      kind: "help",
      area: "Template editor page",
      text: "A new mandate whose role title has any of these as whole words, in order, is drafted from this template: group cfo matches Group CFO – Energy, never Group CFOs. Case doesn't matter.",
    },
    "templateEditorPage.stepOfTheBriefRole": {
      kind: "description",
      area: "Template editor page",
      text: "Step 1 of the brief. Role title and location stay the mandate's own",
    },
    "templateEditorPage.theStrategicPriorityPaletteStep": {
      kind: "description",
      area: "Template editor page",
      text: "The strategic-priority palette step 2 offers. Reason for hire and business driver stay per mandate",
    },
    "templateEditorPage.seedsStepSOrgChart": {
      kind: "description",
      area: "Template editor page",
      text: "Seeds step 3's org chart: the seat above the role, and the seats beneath it",
    },
    "templateEditorPage.thePackagesShapeNeverIts": {
      kind: "description",
      area: "Template editor page",
      text: "The package's shape, never its figures. The salary band is the client's budget, set on each mandate",
    },
    "templateEditorPage.whatACandidateIsScored": {
      kind: "description",
      area: "Template editor page",
      text: "What a candidate is scored against. Each panel with competencies must total exactly 100%",
    },
    "templateEditorPage.whatYouChangedSinceThe": {
      kind: "dialog",
      area: "Template editor page",
      text: "What you changed since the last save will be lost.",
    },
    "templateEditorPage.savedLiveForEveryWorkspace": {
      kind: "toast",
      area: "Template editor page",
      text: "Saved — live for every workspace without its own copy",
    },
    "templateEditorPage.savedAsYourFirmsCopy": {
      kind: "toast",
      area: "Template editor page",
      text: "Saved as your firm's copy",
    },
    "templateEditorPage.saved": { kind: "toast", area: "Template editor page", text: "Saved" },
    "templateEditorPage.archivedNoWorkspaceCanPick": {
      kind: "toast",
      area: "Template editor page",
      text: "Archived — no workspace can pick it now",
    },
    "templateEditorPage.restoredToTheLibrary": {
      kind: "toast",
      area: "Template editor page",
      text: "Restored to the library",
    },
    "templateEditorPage.hiddenFromYourFirmsPicker": {
      kind: "toast",
      area: "Template editor page",
      text: "Hidden from your firm's picker",
    },
    "templateEditorPage.backInYourFirmsPicker": {
      kind: "toast",
      area: "Template editor page",
      text: "Back in your firm's picker",
    },
    "templateEditorPage.resetToTheLibraryVersion": {
      kind: "toast",
      area: "Template editor page",
      text: "Reset to the library version",
    },
    "templateListPage.archivedNoWorkspaceCanPick": {
      kind: "toast",
      area: "Template list page",
      text: "Archived — no workspace can pick it now",
    },
    "templateListPage.restoredToTheLibrary": {
      kind: "toast",
      area: "Template list page",
      text: "Restored to the library",
    },
    "templateListPage.backInYourFirmsPicker": {
      kind: "toast",
      area: "Template list page",
      text: "Back in your firm's picker",
    },
    "templateListPage.hiddenFromYourFirmsPicker": {
      kind: "toast",
      area: "Template list page",
      text: "Hidden from your firm's picker",
    },
    "templateEditorPage.templateCreatedToast": {
      kind: "toast",
      area: "Template editor page",
      text: "Template created",
    },
    "templateEditorPage.aNewLibraryTemplateBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "A new library template. Once saved, every workspace sees it in the picker.",
    },
    "templateEditorPage.aNewTemplateForYourFirmBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "A new template for your firm only.",
    },
    "templateEditorPage.uncavaLibraryAndTheFallbackBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "Uncava library — and the fallback: a role title no keyword matches is drafted from this template, so it can't be archived.",
    },
    "templateEditorPage.archivedNoWorkspaceSeesItBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "Archived. No workspace sees it in the picker or matches a title against it until it is restored. Workspace copies are unaffected.",
    },
    "templateEditorPage.yourFirmsCopyLibraryUpdatedBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "Your firm's copy. Uncava has updated the library version since you customised it. Reset to take the new version, or keep yours.",
    },
    "templateEditorPage.yourFirmsCopyOfALibraryTemplateBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "Your firm's copy of a library template. Library updates don't reach it until you reset.",
    },
    "templateEditorPage.yourFirmsOwnTemplateBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "Your firm's own template — it isn't in the Uncava library.",
    },
    "templateEditorPage.hiddenFromYourFirmsPickerBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "Hidden from your firm's picker and title matching. Saving an edit makes it your firm's own copy.",
    },
    "templateEditorPage.youreViewingTheLibraryVersionBanner": {
      kind: "banner",
      area: "Template editor page",
      text: "You're viewing the Uncava library version. Saving creates your firm's own copy; library updates stop reaching it until you reset.",
    },
  },
);
