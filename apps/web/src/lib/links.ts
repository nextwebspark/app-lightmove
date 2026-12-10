export const TERMS_URL = "https://uncava.com/terms";
export const PRIVACY_URL = "https://uncava.com/privacy";

export const SUPPORT_EMAIL = "support@uncava.com";

export const AI_ON_PEOPLE_DOCS_URL = "https://uncava.com/docs/ai/how-uncava-uses-ai#the-ai-on-people-switches-admins";

/** One section per Settings → Data & retention card; the anchor is the card's heading on the docs page. */
export function dataRetentionDocsUrl(
  section:
    | "contact-lookup"
    | "candidate-privacy"
    | "candidate-retention"
    | "privacy-requests"
    | "sub-processor-changes"
    | "export-workspace-data",
): string {
  return `https://uncava.com/docs/privacy/data-and-retention-settings#${section}`;
}
