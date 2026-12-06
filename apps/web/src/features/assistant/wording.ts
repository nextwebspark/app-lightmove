import { defineWording } from "../../lib/wording/wording";

/** The Assistant screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const assistantWording = defineWording(
  "assistant",
  { page: "Assistant" },
  {
    "assistantApi.theAnswerIsStillBeing": {
      kind: "description",
      area: "Assistant API",
      text: "The answer is still being written",
    },
    "assistantApi.theAssistantCouldNotAnswer": {
      kind: "description",
      area: "Assistant API",
      text: "The assistant could not answer",
    },
    "assistantChangesCard.theReasonsCouldNotBe": {
      kind: "description",
      area: "Assistant changes card",
      text: "The reasons could not be read. Try again in a moment.",
    },
    "assistantChangesCard.readingTheReasonsAWay": {
      kind: "description",
      area: "Assistant changes card",
      text: "Reading the reasons a way out takes…",
    },
    "assistantChangesCard.aWayOutNeedsIts": {
      kind: "description",
      area: "Assistant changes card",
      text: "A way out needs its reason",
    },
    "assistantChangesCard.confirmChangeMadeAsYou": {
      kind: "description",
      area: "Assistant changes card",
      text: "Confirm {ticked} change, made as you",
    },
    "assistantChangesCard.confirmChangesMadeAsYou": {
      kind: "description",
      area: "Assistant changes card",
      text: "Confirm {ticked} changes, made as you",
    },
    "assistantChangesCard.nothingHasChangedYet": {
      kind: "description",
      area: "Assistant changes card",
      text: "Nothing has changed yet",
    },
    "assistantChangesCard.companyItsExecutivesStillAt": {
      kind: "description",
      area: "Assistant changes card",
      text: "Company · its executives still at its old stage move with it",
    },
    "assistantPanel.chatsInThisProject": {
      kind: "description",
      area: "Assistant panel",
      text: "Chats in this project",
    },
    "assistantPanel.noChatsYet": { kind: "empty-state", area: "Assistant panel", text: "No chats yet." },
    "assistantProposalCard.allAlreadyInThisMandate": {
      kind: "description",
      area: "Assistant proposal card",
      text: "All already in this mandate",
    },
    "assistantProposalCard.alreadyInThisMandate": {
      kind: "description",
      area: "Assistant proposal card",
      text: "{filed}, {skipped} already in this mandate",
    },
    "assistantProposalCard.alreadyInThisPosition": {
      kind: "description",
      area: "Assistant proposal card",
      text: "{held} already in this position",
    },
    "assistantQuestionCard.readyToSend": {
      kind: "description",
      area: "Assistant question card",
      text: "Ready to send",
    },
    "assistantQuestionCard.pickAnAnswerToEach": {
      kind: "description",
      area: "Assistant question card",
      text: "Pick an answer to each",
    },
    "assistantStarters.adjacentTransferableTalent": {
      kind: "description",
      area: "Assistant starters",
      text: "Adjacent · transferable talent",
    },
    "assistantStarters.similarSize": { kind: "description", area: "Assistant starters", text: "Similar size" },
    "assistantStarters.findCompaniesForThisMandate": {
      kind: "description",
      area: "Assistant starters",
      text: "Find companies for this mandate.",
    },
    "assistantStarters.assumingRetailToTailorThese": {
      kind: "description",
      area: "Assistant starters",
      text: "Assuming retail — {hiringProfileHint} to tailor these.",
    },
    "assistantTurnView.noChangeCouldBeMadeToast": {
      kind: "toast",
      area: "Assistant turn view",
      text: "No change could be made",
    },
    "assistantTurnView.changeMadeToast": { kind: "toast", area: "Assistant turn view", text: "{made} change made" },
    "assistantTurnView.changesMadeToast": { kind: "toast", area: "Assistant turn view", text: "{made} changes made" },
  },
);
