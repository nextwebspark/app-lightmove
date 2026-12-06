import { request } from "../../../../lib/apiClient";
import type { WordingEntries, WordingEntry, WordingHistoryLine, WordingRelease, WordingReleaseSummary } from "./types";

/** Platform → Wording: the English people read, drafted and published as releases. */
export const WORDING_KEY = ["platform-wording"] as const;
export const WORDING_ENTRIES_KEY = ["platform-wording", "entries"] as const;
export const WORDING_HISTORY_KEY = (key: string) => ["platform-wording", "history", key] as const;
export const WORDING_RELEASES_KEY = ["platform-wording", "releases"] as const;
export const WORDING_RELEASE_KEY = (version: number) => ["platform-wording", "releases", version] as const;

const draftUrl = (key: string) => `/platform/wording/drafts/${encodeURIComponent(key)}`;

export function listEntries(signal?: AbortSignal): Promise<WordingEntries> {
  return request<WordingEntries>("/platform/wording/entries", { signal });
}

export function getHistory(key: string, signal?: AbortSignal): Promise<WordingHistoryLine[]> {
  return request<WordingHistoryLine[]>(`/platform/wording/entries/${encodeURIComponent(key)}/history`, { signal });
}

/** A null text puts the shipped text back once the drafts are published. */
export function saveDraft(key: string, text: string | null, note: string): Promise<WordingEntry> {
  return request<WordingEntry>(draftUrl(key), { method: "PUT", body: { text, note } });
}

/** Undefined for a text the release no longer ships. */
export function discardDraft(key: string): Promise<WordingEntry | undefined> {
  return request<WordingEntry | undefined>(draftUrl(key), { method: "DELETE" });
}

export function listReleases(signal?: AbortSignal): Promise<WordingReleaseSummary[]> {
  return request<WordingReleaseSummary[]>("/platform/wording/releases", { signal });
}

export function getRelease(version: number, signal?: AbortSignal): Promise<WordingRelease> {
  return request<WordingRelease>(`/platform/wording/releases/${version}`, { signal });
}

/** The server asks for a fresh two-factor code first; the apiClient opens Confirm it's you and retries. */
export function publish(note: string): Promise<WordingRelease> {
  return request<WordingRelease>("/platform/wording/releases", { method: "POST", body: { note } });
}

export function putLive(version: number, reason: string): Promise<WordingRelease> {
  return request<WordingRelease>("/platform/wording/live", { method: "PUT", body: { version, reason } });
}
