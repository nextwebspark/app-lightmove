import { request } from "../../../lib/apiClient";
import type { PrivacyJurisdiction } from "../../candidates/api/candidatePrivacyApi";

/**
 * The public page a privacy notice links to (#923): no session, the token in the link is the credential. It names
 * the firm and the kinds of data it holds, never the values, since a link can be forwarded.
 */
export const PRIVACY_PAGE_KEY = (token: string) => ["privacy-page", token] as const;

export type PrivacyCategory =
  | "name_and_role"
  | "career"
  | "location"
  | "work_email"
  | "personal_email"
  | "phone"
  | "linkedin"
  | "compensation"
  | "background"
  | "notes"
  | "documents"
  | "assessments";

export interface PrivacyPage {
  /** Past its date: only the firm's details come back, so the person still knows whom to write to. */
  expired: boolean;
  controllerName: string | null;
  privacyContactEmail: string | null;
  noticeUrl: string | null;
  /** Uncava's own notice to executives (#1490); null until counsel publishes it. */
  uncavaNoticeUrl?: string | null;
  lawfulBasis: "legitimate_interest" | "consent" | "contract" | null;
  /** The door the details came through, a `CandidateSource` token. */
  source: string | null;
  heldSince: string | null;
  categories: PrivacyCategory[];
  expiresAt: string;
  /** What the link was sent for: a notice, an email's stop link, a consent request or a manage link (#1267). */
  purpose: PrivacyLinkPurpose;
  /** A request's own purposes, or a manage link's consents in force; empty for a notice. */
  consents: PrivacyPageConsent[];
  /** What a request asks (V280), or how a manage link words its answers; null on an older request or another link. */
  ask?: PrivacyPageAsk | null;
  /** A request's answers, broadest first, or the answers a manage link may change to. */
  choices?: PrivacyPageChoice[];
  /** The answer confirmed on a request, or a manage link's answer in force; null before one. */
  choice?: PrivacyPageChoice | null;
}

export type PrivacyPageAsk = "position" | "future_roles" | "renewal";
/** `none` lets a renewal end; it records nothing. */
export type PrivacyPageChoice = "all_roles" | "this_role" | "declined" | "none";

export type PrivacyLinkPurpose = "notice" | "opt_out" | "consent" | "manage";
export type PrivacyPageConsentPurpose = "keep_on_file" | "mandate" | "share_with_client" | "marketing";

export interface PrivacyPageConsent {
  id: string;
  purpose: PrivacyPageConsentPurpose;
  status: "requested" | "given" | "declined" | "withdrawn" | "expired";
  /** Still takes an answer on this link; a given consent that is open is a renewal. */
  open: boolean;
  /** The sentence the person answers, kept with their answer. */
  wording: string | null;
  validUntil: string | null;
  answeredAt: string | null;
  /** How long a yes to keeping their details lasts; null for the other purposes. */
  keepOnFileMonths: number | null;
  /** What was answered on this request's link, so a reopened link shows it; null while unanswered. */
  answer: "given" | "declined" | null;
  roleTitle: string | null;
  clientName: string | null;
}

export type ConsentPageAnswer = "given" | "declined" | "withdrawn";

export type PrivacyRequestKind = "copy" | "deletion";

export function getPrivacyPage(token: string, signal?: AbortSignal): Promise<PrivacyPage> {
  return request<PrivacyPage>(`/privacy/links/${encodeURIComponent(token)}`, { signal, anonymous: true });
}

export function objectFromPrivacyPage(token: string): Promise<void> {
  return request<void>(`/privacy/links/${encodeURIComponent(token)}/objection`, { method: "POST", anonymous: true });
}

/** Stop emails: the same door an outreach email's List-Unsubscribe header posts to. */
export function optOutFromPrivacyPage(token: string): Promise<void> {
  return request<void>(`/privacy/links/${encodeURIComponent(token)}/opt-out`, { method: "POST", anonymous: true });
}

export function requestFromPrivacyPage(token: string, kind: PrivacyRequestKind): Promise<void> {
  return request<void>(`/privacy/links/${encodeURIComponent(token)}/requests`, {
    method: "POST",
    body: { kind },
    anonymous: true,
  });
}

/** One answer a request offers, or a manage link's change. Only this records; opening the page never does. */
export function answerChoice(token: string, choice: PrivacyPageChoice): Promise<void> {
  return request<void>(`/privacy/links/${encodeURIComponent(token)}/consents`, {
    method: "POST",
    body: { choice },
    anonymous: true,
  });
}

/** An older page's Yes or No to each purpose, or its Withdraw on a manage link. */
export function answerConsents(token: string, answers: { consentId: string; answer: ConsentPageAnswer }[]): Promise<void> {
  return request<void>(`/privacy/links/${encodeURIComponent(token)}/consents`, {
    method: "POST",
    body: { answers },
    anonymous: true,
  });
}

export const HOSTED_NOTICE_KEY = (key: string) => ["hosted-privacy-notice", key] as const;

/**
 * Uncava's standard notice for a firm (`/privacy-notice/:key`): public, since everyone the firm emails may open it. The
 * facts it is written from, read from the firm's Candidate privacy and retention settings when it is opened.
 */
export interface HostedPrivacyNotice {
  firmName: string;
  privacyContactEmail: string | null;
  /** A search firm working for clients; false for a company hiring for itself. */
  agency: boolean;
  jurisdiction: PrivacyJurisdiction | null;
  lawfulBasis: "legitimate_interest" | "consent" | "contract";
  trackConsent: boolean;
  keepOnFile: boolean;
  keepOnFileMonths: number;
  shareWithClient: boolean;
  marketing: boolean;
  /** Months a record nobody works on is kept before it is reviewed; null when the firm keeps records until asked. */
  retentionMonths: number | null;
  /** The text's edition, recorded against everyone told under it. */
  edition: string;
  /** The later of the edition's date and the firm's last change to what it says. */
  updatedOn: string;
  uncavaNoticeUrl: string | null;
}

/** A firm that now links its own notice: the page points there and holds no other fact. */
export interface MovedPrivacyNotice {
  firmName: string;
  replacedBy: string;
  uncavaNoticeUrl: string | null;
}

export type StandardNoticePage = HostedPrivacyNotice | MovedPrivacyNotice;

export function isMovedNotice(page: StandardNoticePage): page is MovedPrivacyNotice {
  return "replacedBy" in page;
}

export function getHostedNotice(key: string, signal?: AbortSignal): Promise<StandardNoticePage> {
  return request<StandardNoticePage>(`/privacy/notices/${encodeURIComponent(key)}`, { signal, anonymous: true });
}
