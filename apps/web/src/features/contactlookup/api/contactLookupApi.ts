import { request } from "../../../lib/apiClient";
import type { Candidate } from "../../candidates/api/types";

/**
 * Finding an executive's email or phone — the drawer's two Find buttons.
 *
 * <p>Two calls rather than one taking a channel, because the provider bills them from separate pools:
 * one can be refused for want of credits while the other still answers.
 */

/** Whether this deployment looks contacts up at all, and whether this workspace may (#1480). */
export const CONTACT_LOOKUP_CONFIG_KEY = ["contactLookup", "config"] as const;

export interface ContactLookupConfig {
  /** The deployment can look contacts up; without it the buttons do not exist. */
  offered: boolean;
  /** This workspace may, so Find runs. */
  enabled: boolean;
  /** The workspace's jurisdiction holds lookup off; the admin's switch cannot turn it on. */
  locked: boolean;
}

/** `held` and `none` both mean nothing was asked and nothing was spent. */
export type ContactLookupOutcome = "found" | "none" | "held";

export interface ContactLookupResult {
  outcome: ContactLookupOutcome;
  candidate: Candidate;
  creditsSpent: number;
  creditsLeft: number;
}

export function getContactLookupConfig(signal?: AbortSignal): Promise<ContactLookupConfig> {
  return request<ContactLookupConfig>("/contact-lookup/config", { signal });
}

/** Settings → Data & retention → Contact lookup, an admin's. */
export function updateContactLookup(enabled: boolean): Promise<ContactLookupConfig> {
  return request<ContactLookupConfig>("/workspace/contact-lookup", { method: "PUT", body: { enabled } });
}

export function findEmail(projectId: string, candidateId: string): Promise<ContactLookupResult> {
  return request<ContactLookupResult>(contactUrl(projectId, candidateId, "email"), { method: "POST" });
}

export function findPhone(projectId: string, candidateId: string): Promise<ContactLookupResult> {
  return request<ContactLookupResult>(contactUrl(projectId, candidateId, "phone"), { method: "POST" });
}

function contactUrl(projectId: string, candidateId: string, channel: "email" | "phone") {
  return `/projects/${projectId}/candidates/${candidateId}/contact/${channel}`;
}
