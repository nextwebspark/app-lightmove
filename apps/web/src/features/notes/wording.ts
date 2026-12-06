import { defineWording } from "../../lib/wording/wording";

export const notesWording = defineWording(
  "notes",
  { page: "Notes" },
  {
    "mentionPickerList.everyoneOnThisPosition": {
      kind: "description",
      area: "Mention picker list",
      text: "Everyone on this position",
    },
    "mentionPickerList.noOneOnThisPositions": {
      kind: "empty-state",
      area: "Mention picker list",
      text: "No one on this position's team matches.",
    },
    "mentionPickerList.onlyThisPositionsTeamTheyre": {
      kind: "description",
      area: "Mention picker list",
      text: "Only this position's team. They're told who mentioned them, never what the note says.",
    },
    "richNoteEditor.editingInTheLargerView": {
      kind: "description",
      area: "Rich note editor",
      text: "Editing in the larger view…",
    },
  },
);
