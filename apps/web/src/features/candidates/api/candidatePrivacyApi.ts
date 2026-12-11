import { request } from "../../../lib/apiClient";
import type { LawfulBasis } from "./types";

/**
 * The firm as controller of its candidates (#923): named in every privacy notice, its contact taking the replies, its
 * own notice linked. Read by anyone who sends a notice; changed by an admin under Settings → Data & retention.
 */
export const CANDIDATE_PRIVACY_KEY = ["candidate-privacy"] as const;

export interface CandidatePrivacySettings {
  controllerName: string | null;
  privacyContactEmail: string | null;
  noticeUrl: string | null;
  defaultLawfulBasis: LawfulBasis;
  /** The firm's name, contact and notice link are all set: notices can go. */
  readyForNotices: boolean;
  privacyMode: CandidatePrivacyMode;
  keepOnFile: boolean;
  keepOnFileMonths: KeepOnFileMonths;
  shareWithClient: boolean;
  marketing: boolean;
  /** Days before a keep-on-file consent ends that it is asked about again; 0 never asks. */
  renewalDaysBefore: number;
  /** Consent mode is on, the firm's details are set, and at least one purpose is offered (#1267). */
  readyForConsent: boolean;
  /** Where the firm is regulated (#1479); null until chosen. */
  jurisdiction: PrivacyJurisdiction | null;
  /** The jurisdiction holds consent mode and Consent as the default basis (B13). */
  consentRequired: boolean;
  /** Every jurisdiction the deployment holds in consent mode, so a choice locks before it is saved. */
  consentRequiredJurisdictions: PrivacyJurisdiction[];
  /** The firm's notice version in force (#1474); null before the first is published. */
  noticeVersion: string | null;
  /** The firm tracks consent (V280), already on wherever `consentRequired` holds it; `privacyMode` follows it. */
  trackConsent: boolean;
  /** No own link and no published version: every notice links Uncava's standard one, in the firm's name (V285). */
  usesStandardNotice: boolean;
  /** Where the standard notice is, whether or not the firm uses it. */
  standardNoticeUrl: string | null;
}

export type PrivacyJurisdiction = "uae" | "uae_difc" | "uae_adgm" | "eu" | "uk" | "ksa" | "qatar" | "other";

/** Notices alone, or notices and consent requests per purpose (#1267). */
export type CandidatePrivacyMode = "notices" | "consent";

export type KeepOnFileMonths = 12 | 24 | 36;

export interface CandidatePrivacySettingsChange {
  controllerName: string;
  privacyContactEmail: string;
  noticeUrl: string;
  defaultLawfulBasis: LawfulBasis;
  privacyMode: CandidatePrivacyMode;
  keepOnFile: boolean;
  keepOnFileMonths: KeepOnFileMonths;
  shareWithClient: boolean;
  marketing: boolean;
  renewalDaysBefore: number;
  /** Left null keeps what is held. */
  jurisdiction: PrivacyJurisdiction | null;
  /** The switch that replaced the mode (V280), winning over `privacyMode` when both are sent; left out keeps it. */
  trackConsent?: boolean;
}

export function getCandidatePrivacy(signal?: AbortSignal): Promise<CandidatePrivacySettings> {
  return request<CandidatePrivacySettings>("/workspace/candidate-privacy", { signal });
}

export function putCandidatePrivacy(change: CandidatePrivacySettingsChange): Promise<CandidatePrivacySettings> {
  return request<CandidatePrivacySettings>("/workspace/candidate-privacy", { method: "PUT", body: change });
}

/** One published version of the firm's privacy notice (#1474); `current` is the one tellings record now. */
export interface PrivacyNoticeVersion {
  version: string;
  noticeUrl: string;
  publishedAt: string;
  publishedByName: string | null;
  current: boolean;
}

export interface PrivacyNoticeVersions {
  /** Newest first. */
  versions: PrivacyNoticeVersion[];
  /** People last told under a version that is no longer current. */
  toldUnderOlder: number;
}

export const NOTICE_VERSIONS_KEY = ["candidate-privacy", "notice-versions"] as const;

export function getNoticeVersions(signal?: AbortSignal): Promise<PrivacyNoticeVersions> {
  return request<PrivacyNoticeVersions>("/workspace/candidate-privacy/notice-versions", { signal });
}

export function publishNoticeVersion(version: string, noticeUrl: string): Promise<PrivacyNoticeVersions> {
  return request<PrivacyNoticeVersions>("/workspace/candidate-privacy/notice-versions", {
    method: "POST",
    body: { version, noticeUrl },
  });
}
