import { defineWording } from "../../lib/wording/wording";

export const startPageWording = defineWording(
  "startPage",
  { page: "Start page" },
  {
    "startPageNotice.yourStartPageIsNo": {
      kind: "description",
      area: "Start page notice",
      text: "Your start page is no longer available to you, so Uncava opened Home.",
    },
    "startPageSection.uncavaOpensOnHomeToast": {
      kind: "toast",
      area: "Start page section",
      text: "Uncava opens on Home",
    },
    "startPageSection.uncavaWillOpenHereNextToast": {
      kind: "toast",
      area: "Start page section",
      text: "Uncava will open here next time",
    },
    "startPageSection.yourStartPageIsNo": {
      kind: "description",
      area: "Start page section",
      text: "Your start page is no longer available to you, so Uncava opens Home. Choose another below.",
    },
  },
);
