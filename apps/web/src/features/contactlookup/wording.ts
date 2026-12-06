import { defineWording } from "../../lib/wording/wording";

/** The Contact lookup screens' sentences, rewordable from Platform → Wording. Keys are kept once published. */
export const contactLookupWording = defineWording(
  "contactLookup",
  { page: "Contact lookup" },
  {
    "contactDetailsDialog.contactSavedToast": { kind: "toast", area: "Contact details dialog", text: "Contact saved" },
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
    "contactPanel.primaryEmailSetToast": { kind: "toast", area: "Contact panel", text: "Primary email set" },
    "contactPanel.primaryPhoneSetToast": { kind: "toast", area: "Contact panel", text: "Primary phone set" },
    "contactPanel.contactSavedToast": { kind: "toast", area: "Contact panel", text: "Contact saved" },
    "contactPanel.addTheirLinkedinProfileUrl": {
      kind: "description",
      area: "Contact panel",
      text: "Add their LinkedIn profile URL so Uncava can find contacts",
    },
    "copyContactButton.emailCopiedToast": { kind: "toast", area: "Copy contact button", text: "Email copied" },
    "copyContactButton.phoneCopiedToast": { kind: "toast", area: "Copy contact button", text: "Phone copied" },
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
    "useContactLookup.noEmailOnRecordForToast": {
      kind: "toast",
      area: "Contact lookup",
      text: "No email on record for {fullName}",
    },
    "useContactLookup.noPhoneOnRecordForToast": {
      kind: "toast",
      area: "Contact lookup",
      text: "No phone on record for {fullName}",
    },
  },
);
