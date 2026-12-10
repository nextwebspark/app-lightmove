import { request } from "../../../lib/apiClient";

/**
 * Settings → Data & retention's privacy requests: what people asked the firm to do with their data, each due one
 * month after it arrived. An export answers a copy and an erasure everything of the person's; anything else is marked
 * answered here.
 */

export const PRIVACY_REQUESTS_KEY = ["privacy-requests"] as const;

export type RequestedRight = "copy" | "deletion" | "correction" | "other";
export type PrivacyRequestSource = "privacy_page" | "logged";

export interface PrivacyRequest {
  id: string;
  /** Null once the person is gone. */
  personId: string | null;
  personName: string | null;
  right: RequestedRight;
  source: PrivacyRequestSource;
  loggedByName: string | null;
  reference: string | null;
  /** ISO yyyy-MM-dd. */
  receivedOn: string;
  dueOn: string;
}

export interface PrivacyRequests {
  /** Open only, soonest due first. */
  requests: PrivacyRequest[];
  /** ISO yyyy-MM-dd in the workspace's zone, to count days from. */
  today: string;
}

export interface LogPrivacyRequestPayload {
  personId: string;
  right: RequestedRight;
  receivedOn: string;
  reference: string | null;
}

export function getPrivacyRequests(signal?: AbortSignal): Promise<PrivacyRequests> {
  return request<PrivacyRequests>("/workspace/privacy-requests", { signal });
}

export function logPrivacyRequest(payload: LogPrivacyRequestPayload): Promise<PrivacyRequest> {
  return request<PrivacyRequest>("/workspace/privacy-requests", { method: "POST", body: payload });
}

export function markPrivacyRequestAnswered(requestId: string): Promise<void> {
  return request<void>(`/workspace/privacy-requests/${encodeURIComponent(requestId)}/answered`, { method: "POST" });
}
