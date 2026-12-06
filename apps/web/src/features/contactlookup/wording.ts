import { defineWording } from "../../lib/wording/wording";

/** The Contact lookup screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const contactLookupWording = defineWording(
  "contactLookup",
  { page: "Contact lookup" },
  {
    "contactDetailsDialog.contactSavedToast": { kind: "toast", area: "Contact details dialog", text: "Contact saved" },
    "contactDetailsDialog.addTheirLinkedinProfileUrl": {
      kind: "description",
      area: "Contact details dialog",
      text: "Add their LinkedIn profile URL so Uncava can find contacts",
    },
    "contactDetailsDialog.saveOrCancelYourChanges": {
      kind: "description",
      area: "Contact details dialog",
      text: "Save or cancel your changes first",
    },
    "contactDetailsDialog.aLookupFoundNoneType": {
      kind: "description",
      area: "Contact details dialog",
      text: "A lookup found none. Type one in if you have it.",
    },
    "contactDetailsDialog.typeOneInToKeep": {
      kind: "description",
      area: "Contact details dialog",
      text: "Type one in to keep it on their record.",
    },
    "contactDetailsDialog.typeOneIn": { kind: "description", area: "Contact details dialog", text: "Type one in." },
    "contactDetailsDialog.typeOneInUncavaCan": {
      kind: "description",
      area: "Contact details dialog",
      text: "Type one in. Uncava can find one once their LinkedIn profile URL is added.",
    },
    "contactDetailsDialog.typeOneInOrFind": {
      kind: "description",
      area: "Contact details dialog",
      text: "Type one in, or find it with Uncava.",
    },
    "contactPanel.primarySetToast": { kind: "toast", area: "Contact panel", text: "Primary {channel} set" },
    "contactPanel.contactSavedToast": { kind: "toast", area: "Contact panel", text: "Contact saved" },
    "contactPanel.addTheirLinkedinProfileUrl": {
      kind: "description",
      area: "Contact panel",
      text: "Add their LinkedIn profile URL so Uncava can find contacts",
    },
    "copyContactButton.copiedToast": { kind: "toast", area: "Copy contact button", text: "{what} copied" },
    "copyContactButton.couldntCopyToast": { kind: "toast", area: "Copy contact button", text: "Couldn't copy" },
    "phoneActions.addedFromSLocation": {
      kind: "description",
      area: "Phone actions",
      text: "{code} added from {firstName}'s location ({locationCountry})",
    },
    "phoneActions.addedFromYourFirmsCountry": {
      kind: "description",
      area: "Phone actions",
      text: "{code} added from your firm's country",
    },
    "useContactLookup.noOnRecordForToast": {
      kind: "toast",
      area: "Contact lookup",
      text: "No {channel} on record for {fullName}",
    },
  },
);
