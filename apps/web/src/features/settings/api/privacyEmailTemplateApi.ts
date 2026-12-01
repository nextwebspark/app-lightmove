import { request } from "../../../lib/apiClient";

/** The firm's own words for the consent renewal email (#1477); `custom` false is Uncava's default wording. */
export interface PrivacyEmailTemplate {
  kind: "consent_renewal";
  subject: string;
  body: string;
  custom: boolean;
  defaultSubject: string;
  defaultBody: string;
  /** The names a `{{name}}` may use. */
  variables: string[];
  updatedByName: string | null;
  updatedAt: string | null;
}

export const RENEWAL_TEMPLATE_KEY = ["privacy-email-templates", "consent_renewal"] as const;
const URL = "/workspace/privacy-email-templates/consent_renewal";

export function getRenewalTemplate(signal?: AbortSignal): Promise<PrivacyEmailTemplate> {
  return request<PrivacyEmailTemplate>(URL, { signal });
}

export function putRenewalTemplate(subject: string, body: string): Promise<PrivacyEmailTemplate> {
  return request<PrivacyEmailTemplate>(URL, { method: "PUT", body: { subject, body } });
}

export function resetRenewalTemplate(): Promise<PrivacyEmailTemplate> {
  return request<PrivacyEmailTemplate>(URL, { method: "DELETE" });
}
