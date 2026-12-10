import type { HostedPrivacyNotice } from "../api/privacyPageApi";

/** A firm's standard notice as the API answers it, for the copy's and the page's tests. */
export const STANDARD_NOTICE: HostedPrivacyNotice = {
  firmName: "Meridian Search Partners FZ-LLC",
  privacyContactEmail: "privacy@meridian.example",
  agency: true,
  jurisdiction: "eu",
  lawfulBasis: "legitimate_interest",
  trackConsent: false,
  keepOnFile: true,
  keepOnFileMonths: 24,
  shareWithClient: true,
  marketing: false,
  retentionMonths: 24,
  edition: "uncava-2026-12",
  updatedOn: "2026-12-10",
  uncavaNoticeUrl: "https://uncava.com/executive-privacy",
  replacedBy: null,
};
