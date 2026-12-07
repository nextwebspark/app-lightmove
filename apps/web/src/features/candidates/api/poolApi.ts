import { request, requestBlob } from "../../../lib/apiClient";
import { HISTORY_LIMIT, type ActivityHistory } from "./personCrmApi";
import type {
  BulkConsentRequestResult,
  BulkPrivacyNoticeResult,
  CandidateTag,
  CandidateTagColour,
  DataRequestDetails,
  LawfulBasis,
  MapToPositionResult,
  PersonErasureConfirmation,
  PersonErasurePreview,
  PersonNote,
  PersonRecord,
  PersonTimelinePage,
  PoolFilters,
  PoolPage,
  RecordConsentChoicePayload,
  TimelineGroup,
  RevisePersonNotePayload,
  SubjectAccessPreview,
  WritePersonNotePayload,
} from "./types";

/**
 * The workspace's people outside any one position — the Candidates page, its drawer and the tag
 * catalog. Staff-only: every route is the workspace's CANDIDATE_POOL_MANAGE, which no client holds.
 *
 * <p>Every key hangs off {@link POOL_KEY}, so a change to anyone refreshes the list, the drawer and the
 * feed in one invalidation.
 */
export const POOL_KEY = ["candidate-pool"] as const;

/** The privacy views' counts as the server names them. */
interface CamelCasePrivacyCounts {
  notNotified?: number;
  noticeOutdated?: number;
}
export const POOL_PAGE_KEY = (filters: PoolFilters, page: number, size: number) =>
  [...POOL_KEY, "page", filters, page, size] as const;
/** Outside {@link POOL_KEY}: a person's change never changes how many people there are. */
export const POOL_COUNT_KEY = ["candidate-pool-count"] as const;
export const PERSON_RECORD_KEY = (personId: string) => [...POOL_KEY, "person", personId] as const;
export const POOL_NOTES_KEY = (personId: string) => [...POOL_KEY, "notes", personId] as const;
/** Under the timeline prefix `personChangedKeys` refreshes, so a change to the person reaches it. */
export const PERSON_HISTORY_KEY = (personId: string) => [...POOL_KEY, "timeline", personId, "history"] as const;
export const ACTIVITY_FEED_KEY = (filters: ActivityFilters) => [...POOL_KEY, "activity", filters] as const;
export const TAGS_KEY = ["candidate-tags"] as const;

/** The Activity view's filters; an empty value is no filter. */
export interface ActivityFilters {
  actor: string;
  position: string;
  group: TimelineGroup | "";
  /** An ISO instant, or empty for all time. */
  from: string;
}

function poolQueryOf(filters: PoolFilters): URLSearchParams {
  const params = new URLSearchParams();
  const text: [string, string][] = [
    ["q", filters.q],
    ["name", filters.name],
    ["title", filters.title],
    ["company", filters.company],
  ];
  for (const [key, value] of text) if (value.trim()) params.set(key, value.trim());
  if (filters.view !== "all") params.set("view", filters.view);
  const lists: [string, readonly string[]][] = [
    ["tag", filters.tagIds],
    ["position", filters.positions],
    ["status", filters.statuses],
    ["pipelineStage", filters.pipelineStages],
    ["owner", filters.owners],
    ["country", filters.countries],
    ["linkedin", filters.linkedin],
    ["contact", filters.contacts],
    ["experience", filters.experience],
    ["activity", filters.activity],
    ["seniority", filters.seniorities],
    ["source", filters.sources],
    ["added", filters.added],
    ["doNotContact", filters.doNotContact],
    ["consent", filters.consent],
  ];
  for (const [key, values] of lists) for (const value of values) params.append(key, value);
  params.set("sort", filters.sort);
  params.set("direction", filters.direction);
  return params;
}

export function listPool(
  filters: PoolFilters,
  page: number,
  size: number,
  signal?: AbortSignal,
): Promise<PoolPage> {
  const params = poolQueryOf(filters);
  params.set("page", String(page));
  params.set("size", String(size));
  return request<PoolPage & { viewCounts: CamelCasePrivacyCounts }>(`/candidates?${params}`, { signal }).then(
    (page) => ({
      ...page,
      viewCounts: {
        ...page.viewCounts,
        not_notified: page.viewCounts.notNotified ?? 0,
        notice_outdated: page.viewCounts.noticeOutdated ?? 0,
      },
    }),
  );
}

/** Everyone the filters show, as the CSV the server writes. */
export function exportPool(filters: PoolFilters): Promise<Blob> {
  return requestBlob(`/candidates/export?${poolQueryOf(filters)}`);
}

/** Exactly the people ticked — in the body, since a long selection would not fit in a query string. */
export function exportPeople(personIds: string[]): Promise<Blob> {
  return requestBlob("/candidates/export", { method: "POST", body: { personIds } });
}

export async function poolCount(signal?: AbortSignal): Promise<number> {
  return (await request<{ count: number }>("/candidates/count", { signal })).count;
}

/** The reads one person's change can alter: them, their notes and timeline, the list and the feed. */
export function personChangedKeys(personId: string) {
  return [
    PERSON_RECORD_KEY(personId),
    POOL_NOTES_KEY(personId),
    [...POOL_KEY, "timeline", personId],
    [...POOL_KEY, "page"],
    [...POOL_KEY, "activity"],
  ] as const;
}

export function getPerson(personId: string, signal?: AbortSignal): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}`, { signal });
}

export function setOwner(personId: string, ownerUserId: string | null): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/owner`, { method: "PUT", body: { ownerUserId } });
}

export const ERASE_PREVIEW_KEY = (personId: string) => [...POOL_KEY, "erase-preview", personId] as const;

export function getErasePreview(personId: string, signal?: AbortSignal): Promise<PersonErasurePreview> {
  return request<PersonErasurePreview>(`/candidates/${personId}/erase-preview`, { signal });
}

/** Deletes the person for good; `suppress` keeps every door from filing them again. Answers the letter confirming it. */
export function erasePerson(
  personId: string,
  confirmName: string,
  suppress: boolean,
  dataRequest: DataRequestDetails,
): Promise<PersonErasureConfirmation> {
  return request<PersonErasureConfirmation>(`/candidates/${personId}/erase`, {
    method: "POST",
    body: { confirmName, suppress, ...dataRequest },
  });
}

export const SUBJECT_ACCESS_PREVIEW_KEY = (personId: string) =>
  [...POOL_KEY, "subject-access-preview", personId] as const;

export function getSubjectAccessPreview(personId: string, signal?: AbortSignal): Promise<SubjectAccessPreview> {
  return request<SubjectAccessPreview>(`/candidates/${personId}/subject-access-preview`, { signal });
}

/** Everything held on the person as one zip, to answer their subject access request (an admin's; audited). */
export function exportSubjectAccess(personId: string, dataRequest: DataRequestDetails): Promise<Blob> {
  const query = new URLSearchParams();
  if (dataRequest.requestReference) query.set("requestReference", dataRequest.requestReference);
  if (dataRequest.requestReceivedOn) query.set("requestReceivedOn", dataRequest.requestReceivedOn);
  const queryText = query.toString();
  return requestBlob(`/candidates/${personId}/subject-access-export${queryText ? `?${queryText}` : ""}`);
}

export function setDoNotContact(
  personId: string,
  doNotContact: boolean,
  reason?: string,
): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/do-not-contact`, {
    method: "PUT",
    body: { doNotContact, reason },
  });
}

/** Restricts processing (a reason, and optionally the suppression list as an objection) or lifts it. */
export function setProcessingRestriction(
  personId: string,
  restricted: boolean,
  reason?: string,
  suppress?: boolean,
): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/processing-restriction`, {
    method: "PUT",
    body: { restricted, reason, suppress },
  });
}

/** A basis to record on the person, or null to put them back on the workspace's default (#923). */
export function setLawfulBasis(personId: string, lawfulBasis: LawfulBasis | null): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/lawful-basis`, { method: "PUT", body: { lawfulBasis } });
}

/** Emails the person a privacy notice from Uncava in the firm's name; they are marked notified once it goes. */
export function sendPrivacyNotice(personId: string): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/privacy-notice`, { method: "POST" });
}

/** Records that a colleague told them another way; `notifiedOn` is a `YYYY-MM-DD` day, today or earlier. */
export function markNotified(personId: string, notifiedOn: string): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/privacy-notice/marked`, {
    method: "POST",
    body: { notifiedOn },
  });
}

/** Asks them by email (V280): about one of their positions and future roles, or about future roles alone. */
export function requestConsent(personId: string, projectId: string | null): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/consent-requests`, {
    method: "POST",
    body: projectId ? { projectId } : {},
  });
}

/** Asks everyone it can about future roles; who it could not ask comes back with why. */
export function requestConsents(personIds: string[]): Promise<BulkConsentRequestResult> {
  return request<BulkConsentRequestResult>("/candidates/bulk/consent-requests", {
    method: "POST",
    body: { personIds },
  });
}

/** One of four answers a colleague records (V280), proved by a note and the person's consent evidence files. */
export function recordConsentChoice(personId: string, body: RecordConsentChoicePayload): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/consent`, { method: "PUT", body });
}

/** Sends everyone it can; who it could not reach comes back with why, never dropped silently. */
export function sendPrivacyNotices(personIds: string[]): Promise<BulkPrivacyNoticeResult> {
  return request<BulkPrivacyNoticeResult>("/candidates/bulk/privacy-notice", {
    method: "POST",
    body: { personIds },
  });
}

export function tagPerson(personId: string, tagId: string): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/tags/${tagId}`, { method: "PUT" });
}

export function untagPerson(personId: string, tagId: string): Promise<PersonRecord> {
  return request<PersonRecord>(`/candidates/${personId}/tags/${tagId}`, { method: "DELETE" });
}

export function retagPeople(personIds: string[], tagIds: string[], remove: boolean): Promise<{ changed: number }> {
  return request<{ changed: number }>("/candidates/bulk/tags", {
    method: "POST",
    body: { personIds, tagIds, remove },
  });
}

export function assignOwners(personIds: string[], ownerUserId: string | null): Promise<{ changed: number }> {
  return request<{ changed: number }>("/candidates/bulk/owner", {
    method: "POST",
    body: { personIds, ownerUserId },
  });
}

/** Researches the person again, as their profile reads now; the answer lands a minute or two later. */
export function refreshResearch(personId: string): Promise<{ changed: number }> {
  return request<{ changed: number }>(`/candidates/${personId}/research`, { method: "POST" });
}

/** As {@link refreshResearch} for each person; `changed` counts who was sent (no LinkedIn profile, or restricted, is not). */
export function refreshResearchOfPeople(personIds: string[]): Promise<{ changed: number }> {
  return request<{ changed: number }>("/candidates/bulk/research", { method: "POST", body: { personIds } });
}

/** Adds the people to a position as Identified; someone already in it stays as they are. */
export function addToPosition(projectId: string, personIds: string[]): Promise<MapToPositionResult> {
  return request<MapToPositionResult>("/candidates/bulk/position", {
    method: "POST",
    body: { projectId, personIds },
  });
}

export function getPoolNotes(personId: string, signal?: AbortSignal): Promise<PersonNote[]> {
  return request<PersonNote[]>(`/candidates/${personId}/notes`, { signal });
}

export function writePoolNote(personId: string, note: WritePersonNotePayload): Promise<PersonNote> {
  return request<PersonNote>(`/candidates/${personId}/notes`, { method: "POST", body: note });
}

export function revisePoolNote(personId: string, noteId: string, note: RevisePersonNotePayload): Promise<PersonNote> {
  return request<PersonNote>(`/candidates/${personId}/notes/${noteId}`, { method: "PUT", body: note });
}

export function removePoolNote(personId: string, noteId: string): Promise<void> {
  return request<void>(`/candidates/${personId}/notes/${noteId}`, { method: "DELETE" });
}

/** Takes a delete back while the note is still held; a live note answers as it is. */
export function restorePoolNote(personId: string, noteId: string): Promise<PersonNote> {
  return request<PersonNote>(`/candidates/${personId}/notes/${noteId}/restore`, { method: "POST" });
}

export function pinPoolNote(personId: string, noteId: string, pinned: boolean): Promise<PersonNote> {
  return request<PersonNote>(`/candidates/${personId}/notes/${noteId}/pin`, {
    method: "PATCH",
    body: { pinned },
  });
}

/**
 * The person's changes and each position's milestones, whole, in one read: the Candidates drawer's Activity counts and
 * filters what it holds. Past {@link HISTORY_LIMIT} lines it says so rather than paging.
 */
export async function getPersonHistory(personId: string, signal?: AbortSignal): Promise<ActivityHistory> {
  const read = await request<PersonTimelinePage>(`/candidates/${personId}/timeline?limit=${HISTORY_LIMIT}`, {
    signal,
  });
  return { entries: read.entries, truncated: read.nextCursor != null };
}

export function getActivityFeed(
  filters: ActivityFilters,
  before: number | null,
  signal?: AbortSignal,
): Promise<PersonTimelinePage> {
  const params = new URLSearchParams();
  if (filters.actor) params.set("actor", filters.actor);
  if (filters.position) params.set("position", filters.position);
  if (filters.group) params.set("group", filters.group);
  if (filters.from) params.set("from", filters.from);
  if (before != null) params.set("before", String(before));
  params.set("limit", "24");
  return request<PersonTimelinePage>(`/candidates/activity?${params}`, { signal });
}

export function tagCatalog(signal?: AbortSignal): Promise<CandidateTag[]> {
  return request<CandidateTag[]>("/candidate-tags", { signal });
}

export function createTag(label: string, colour?: CandidateTagColour): Promise<CandidateTag> {
  return request<CandidateTag>("/candidate-tags", { method: "POST", body: { label, colour } });
}

/** An admin's change; each field left out is left as it is. */
export function updateTag(
  tagId: string,
  change: { label?: string; colour?: CandidateTagColour; retired?: boolean },
): Promise<CandidateTag> {
  return request<CandidateTag>(`/candidate-tags/${tagId}`, { method: "PATCH", body: change });
}
