import { defineWording } from "../../lib/wording/wording";

/** The Custom columns screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const customColumnsWording = defineWording(
  "customColumns",
  { page: "Custom columns" },
  {
    "useDeleteCustomColumn.isBackToast": { kind: "toast", area: "Delete custom column", text: "{label} is back." },
    "useDeleteCustomColumn.columnRemovedTheValuesStayToast": {
      kind: "toast",
      area: "Delete custom column",
      text: "Column removed. The values stay on the rows.",
    },
  },
);
