import { isLinkedInProfileUrl } from "../../../lib/linkedinUrls";
import { formatInstantDate, formatInstantDateTime } from "../../../lib/datetime";
import type { RetentionErased, SuppressionKind, SuppressionReason } from "../api/dataRetentionApi";
import { settingsWording } from "../wording";

/**
 * Settings → Data & retention's words (`Settings.dc.html`, `data`), worked out from the period alone so every
 * sentence is tested without a screen. Null months is "never delete".
 */

export const NEVER = "never";

export function periodLabel(months: number | null): string {
  return months === null ? "Never delete" : `${months} months`;
}

export function retentionNote(months: number | null): string {
  return months === null ? settingsWording.text("dataRetention.retentionIsOffCandidatesStay") : settingsWording.text("dataRetention.nobodyIsDeletedWithoutYour");
}

/** In consent mode each consent standing keeps its own clock (#1475), and the period goes unused. */
export function consentClocksNote(): string {
  return settingsWording.text("dataRetention.consentClocksNote");
}

function monthsPhrase(months: number): string {
  return months === 1 ? "1 month" : `${months} months`;
}

/** Who the never-contacted rule (#1490) reaches; an admin's Keep holds against it for good. */
export function neverContactedDescription(months: number): string {
  return `Added over ${monthsPhrase(months)} ago, never contacted, no consent, and on no live position.`;
}

export function neverContactedSummary(total: number): string {
  return total === 0 ? settingsWording.text("dataRetention.nobodyMatchesToday") : settingsWording.text("dataRetention.matchToday", {
    peopleCount: peopleCount(total),
  });
}

export function neverContactedAutoNote(autoErase: boolean): string {
  return autoErase
    ? settingsWording.text("dataRetention.onEveryNightAnyoneWho")
    : settingsWording.text("dataRetention.offNobodyIsDeletedUnless");
}

export function neverContactedDeleteTitle(count: number): string {
  return count === 1
    ? "Delete 1 never-contacted candidate permanently?"
    : `Delete ${count} never-contacted candidates permanently?`;
}

/** The number typed back before a bulk delete: digits only, so "1,200" and " 1200 " both read as 1200. */
export function typedCountMatches(expected: number, typed: string): boolean {
  const digits = typed.replace(/[\s,]/g, "");
  return /^\d+$/.test(digits) && Number(digits) === expected;
}

export function neverContactedErasedToast(result: { erased: number; sendInFlight: number; remaining: number }): string {
  const deleted =
    result.erased === 1 ? "1 candidate deleted permanently" : `${result.erased} candidates deleted permanently`;
  const left: string[] = [];
  if (result.sendInFlight > 0) left.push(`${peopleCount(result.sendInFlight)} still being emailed, kept`);
  if (result.remaining > 0) left.push(`${peopleCount(result.remaining)} still match`);
  return left.length === 0 ? deleted : `${deleted} · ${left.join(", ")}`;
}

export function dueSubtitle(savedMonths: number | null): string {
  if (savedMonths === null) return settingsWording.text("dataRetention.retentionIsOffSoNobody");
  return settingsWording.text("dataRetention.dueSubtitle", { savedMonths });
}

/** The Due for deletion row on the retention card, beside its count. */
export function dueSummary(savedMonths: number | null, total: number): string {
  if (savedMonths === null) return settingsWording.text("dataRetention.retentionIsOffSoNobody");
  return total === 0 ? settingsWording.text("dataRetention.nobodyIsDue") : settingsWording.text("dataRetention.dueSummary", {
    savedMonths,
  });
}

export function dueEmptyBody(savedMonths: number | null): string {
  return savedMonths === null ? settingsWording.text("dataRetention.retentionIsOffChooseA") : settingsWording.text("dataRetention.nothingIsDeletedUntilYou");
}

export function suppressionSummary(count: number): string {
  if (count === 0) return "No entries";
  return count === 1 ? "1 entry" : `${count} entries`;
}

export function savedToast(months: number | null): string {
  return months === null ? settingsWording.text("dataRetention.retentionTurnedOff") : settingsWording.text("dataRetention.candidatesAreNowKeptFor", {
    months,
  });
}

/** The positions a due person was on, none of them live, or they would not be due. */
export function positionsPhrase(count: number): string {
  return count === 1 ? "1 position, none live" : `${count} positions, none live`;
}

export function peopleCount(count: number): string {
  return count === 1 ? "1 person" : `${count} people`;
}

/** "Dina and Karim"; "Dina, Karim and Rami". */
export function namesSentence(names: readonly string[]): string {
  if (names.length <= 2) return names.join(" and ");
  return `${names.slice(0, -1).join(", ")} and ${names[names.length - 1]}`;
}

export function deleteTitle(count: number): string {
  return count === 1 ? "Delete 1 candidate permanently?" : `Delete ${count} candidates permanently?`;
}

/** What a delete did, including who it left for the next review and why. */
export function erasedToast(result: RetentionErased): string {
  const deleted =
    result.erased === 1 ? "1 candidate deleted permanently" : `${result.erased} candidates deleted permanently`;
  const left: string[] = [];
  if (result.noLongerDue > 0) left.push(`${peopleCount(result.noLongerDue)} no longer due`);
  if (result.sendInFlight > 0) left.push(`${peopleCount(result.sendInFlight)} still being emailed`);
  return left.length === 0 ? deleted : `${deleted} · ${left.join(", ")} kept`;
}

/** "14 Aug 2024" in the viewer's zone and date format. */
export function dayOf(isoInstant: string): string {
  return formatInstantDate(isoInstant) ?? "—";
}

const LAST_ACTIVITY: Record<string, string> = {
  RETENTION_KEPT: "Kept by an admin",
  ADDED_TO_POOL: "Added",
  MAPPED: "Added to a position",
  UNMAPPED: "Removed from a position",
  STATUS_CHANGED: "Status changed",
  TRIAGE_STATUS_CHANGED: "Stage changed",
  NOTE_ADDED: "Note added",
  NOTE_EDITED: "Note edited",
  NOTE_REMOVED: "Note removed",
  NOTE_RESTORED: "Note restored",
  EMAIL_SENT: "Email sent",
  EMAIL_REPLIED: "Replied",
  OUTREACH_ENROLLED: "Added to a sequence",
  OUTREACH_STOPPED: "Sequence stopped",
  MEETING_BOOKED: "Call booked",
  MEETING_RESCHEDULED: "Call moved",
  MEETING_CANCELLED: "Call cancelled",
  PROFILE_EDITED: "Profile edited",
  CONTACTS_EDITED: "Contacts edited",
  CONTACT_FOUND: "Contact looked up",
  RESEARCHED: "Researched",
  DOCUMENT_ADDED: "Document added",
  DOCUMENT_VERSION_ADDED: "Document added",
  TASK_CREATED: "Task added",
  TASK_COMPLETED: "Task done",
};

/** The last thing that happened to someone, in a word or two; anything else is an edit to their record. */
export function lastActivityPhrase(kind: string | null): string {
  if (kind === null) return "Added";
  return LAST_ACTIVITY[kind] ?? "Record updated";
}

export function suppressionKindLabel(kind: SuppressionKind): string {
  return kind === "linkedin" ? "LinkedIn" : "Email";
}

export function suppressionReasonLabel(reason: SuppressionReason): string {
  switch (reason) {
    case "erased":
      return "Erased";
    case "objected":
      return "Objected";
    case "manual":
      return "Added by an admin";
  }
}

export function suppressionRemoveBody(reason: SuppressionReason): string {
  if (reason === "erased") {
    return settingsWording.text("dataRetention.thisEntryCameFromA");
  }
  if (reason === "objected") {
    return settingsWording.text("dataRetention.theyObjectedToBeingContacted");
  }
  return settingsWording.text("dataRetention.anyoneCanThenAddThis");
}

/** The client's half of the server's rule: a member profile link, `https://` optional. */
export function linkedinProfileProblem(value: string): string | null {
  const trimmed = value.trim();
  if (!trimmed) return null;
  return isLinkedInProfileUrl(trimmed)
    ? null
    : settingsWording.text("dataRetention.pasteALinkedinProfileLink");
}

/** "1.4 GB", "318 MB", "54 KB": an export runs from a few kilobytes to gigabytes. */
export function exportSizeLabel(bytes: number): string {
  const units = ["KB", "MB", "GB"];
  let size = bytes / 1024;
  let unit = 0;
  while (size >= 1024 && unit < units.length - 1) {
    size /= 1024;
    unit += 1;
  }
  return `${size >= 10 || unit === 0 ? Math.max(1, Math.round(size)) : Number(size.toFixed(1))} ${units[unit]}`;
}

/** "5 Oct 2026, 14:09" in the viewer's zone and formats. */
export function momentOf(isoInstant: string): string {
  return formatInstantDateTime(isoInstant) ?? "—";
}

/** "expires in 7 days", or "expires within a day" for the last of them. */
export function expiresInPhrase(isoInstant: string, now: Date = new Date()): string {
  const left = new Date(isoInstant).getTime() - now.getTime();
  if (left < 86_400_000) return "expires within a day";
  const days = Math.ceil(left / 86_400_000);
  return `expires in ${days} ${days === 1 ? "day" : "days"}`;
}
