import { fillPlaceholders, placeholdersOf } from "../../../../lib/wording/wording";
import { vocabularyFor } from "../../../workspace/lib/vocabulary";
import type { WordingEntry, WordingKind, WordingSurface } from "../api/types";

export const WORDING_PATH = "/platform/wording";
export const WORDING_RELEASES_PATH = `${WORDING_PATH}/releases`;
export const DRAFT_NOTE_LIMIT = 300;
export const RELEASE_NOTE_LIMIT = 500;

export const KIND_LABELS: Record<WordingKind, string> = {
  error: "Error",
  toast: "Toast",
  "empty-state": "Empty state",
  description: "Description",
  help: "Help",
  dialog: "Dialog",
  banner: "Banner",
  email: "Email",
  report: "Report",
};

export const SURFACE_LABELS: Record<WordingSurface, string> = { SCREENS: "Screens", EMAILS: "Emails", REPORTS: "Reports" };

export type WordingFilter = "all" | "edited" | "drafts" | "changed";

export type WordingPillTone = "plain" | "edited" | "draft" | "changed" | "danger";

/** What a row says of itself: a draft first, since it is what a super admin is in the middle of. */
export function statusOf(entry: WordingEntry): { label: string; tone: WordingPillTone } {
  if (entry.draft) return { label: "Draft", tone: "draft" };
  switch (entry.status) {
    case "EDITED":
      return { label: "Edited", tone: "edited" };
    case "SHIPPED_TEXT_CHANGED":
      return { label: "Shipped text changed", tone: "changed" };
    case "EDIT_SET_ASIDE":
      return { label: "Edit set aside", tone: "danger" };
    default:
      return { label: "Shipped", tone: "plain" };
  }
}

export function matchesFilter(entry: WordingEntry, filter: WordingFilter): boolean {
  if (filter === "edited") return entry.liveText !== null;
  if (filter === "drafts") return entry.draft !== null;
  if (filter === "changed") return entry.status === "SHIPPED_TEXT_CHANGED" || entry.status === "EDIT_SET_ASIDE";
  return true;
}

export function matchesSearch(entry: WordingEntry, query: string): boolean {
  const sought = query.trim().toLowerCase();
  if (!sought) return true;
  return [entry.key, entry.page, entry.area, entry.shippedText, entry.servedText, entry.draft?.text ?? ""].some((field) =>
    field.toLowerCase().includes(sought),
  );
}

/** The text a draft would serve: a reset is the shipped text. */
export function draftTextOf(entry: WordingEntry): string | null {
  if (!entry.draft) return null;
  return entry.draft.text ?? entry.shippedText;
}

/** Placeholders the shipped text has that the edit lost, and ones the edit added. */
export function placeholderProblems(entry: WordingEntry, text: string): { missing: string[]; extra: string[] } {
  const present = new Set(placeholdersOf(text));
  return {
    missing: entry.placeholders.filter((name) => !present.has(name)),
    extra: [...present].filter((name) => !entry.placeholders.includes(name)),
  };
}

const PLACEHOLDER_HINTS: Record<string, string> = {
  name: "The position's or person's name",
  email: "The reader's address",
  inviter: "Who sent the invitation",
  workspace: "The workspace's name",
  count: "A number",
  unit: "Business unit, or Client in an agency workspace",
  units: "Business units, or Clients in an agency workspace",
  contact: "Hiring manager, or Client contact in an agency workspace",
  contacts: "Hiring managers, or Client contacts in an agency workspace",
  firstName: "Reader's first name",
  workspaceName: "Workspace's name",
  inviterName: "Who invited them",
  actorName: "Colleague who acted",
  adderName: "Who added them",
  colleagueName: "Who recorded it",
  clientName: "Client's name",
  positionTitle: "Position's title",
  executiveName: "Executive's name",
  taskTitle: "Task's title",
  role: "Reader's role",
  due: "Task's due date",
  date: "Today's date",
  lifetime: "Invitation's lifetime",
  lockedUntil: "Lock's end",
  providerName: "Mail provider",
  expiresOn: "Expiry date",
  daysLeft: "Days to go",
  graceDays: "Days of grace",
  usedPercent: "Share used",
  creditsLeft: "Credits, with unit",
  credits: "Credits, with unit",
  resetsOn: "Reset date",
  endsOn: "Trial's end",
  purgedOn: "Deletion date",
  dueOn: "Due date",
  records: "Records, with unit",
  files: "Files, with unit",
  certificateId: "Certificate's number",
  sha256: "Certificate's fingerprint",
  invitedEmail: "Invited address",
  signedInEmail: "Signed-in address",
  leftWorkspace: "Workspace left",
  currentWorkspace: "Workspace now",
  sectorLower: "Sector, lower case",
  totalSize: "Files' total size",
  limit: "The size limit",
  currency: "Pay's currency",
  share: "Group's share",
  candidateName: "Candidate's name",
};

export function placeholderHint(name: string): string {
  return PLACEHOLDER_HINTS[name] ?? "Filled in for each reader";
}

const SAMPLE_VALUES: Record<string, string> = {
  name: "VP Finance, EMEA",
  email: "amara@northwind.co",
  inviter: "Daniel Okafor",
  workspace: "Meridian Search Partners",
  count: "3",
  firstName: "Amara",
  workspaceName: "Meridian Search Partners",
  inviterName: "Daniel Okafor",
  actorName: "Daniel Okafor",
  adderName: "Daniel Okafor",
  colleagueName: "Daniel Okafor",
  clientName: "Northwind Group",
  positionTitle: "VP Finance, EMEA",
  executiveName: "Sofia Lindqvist",
  taskTitle: "Shortlist call",
  role: "member",
  due: "12 Mar, 14:30",
  date: "Thursday 12 March",
  lifetime: "7 days",
  lockedUntil: "14:30 (Europe/London)",
  providerName: "Microsoft",
  expiresOn: "12 March 2027",
  daysLeft: "5",
  graceDays: "7",
  usedPercent: "80%",
  creditsLeft: "40 credits",
  credits: "120 credits",
  resetsOn: "1 April",
  endsOn: "12 March",
  purgedOn: "12 March 2027",
  dueOn: "19 March",
  records: "1,204 records",
  files: "37 files",
  certificateId: "DEL-2027-0412",
  sha256: "9f86d081884c7d65",
  currency: "GBP",
  share: "60",
  candidateName: "Alex Morgan",
};

/** The preview's two readers: the same text in a company workspace and an agency one. */
export function previewsOf(text: string): { mode: string; text: string }[] {
  return (["COMPANY", "AGENCY"] as const).map((mode) => {
    const vocabulary = vocabularyFor(mode);
    const values: Record<string, string> = {
      ...SAMPLE_VALUES,
      role: /\ban \{role\}/.test(text) ? "admin" : SAMPLE_VALUES.role,
      unit: vocabulary.unit,
      units: vocabulary.units,
      unitLower: vocabulary.unitLower,
      unitsLower: vocabulary.unitsLower,
      contact: vocabulary.contact,
      contacts: vocabulary.contacts,
      contactLower: vocabulary.contactLower,
      contactsLower: vocabulary.contactsLower,
    };
    return {
      mode: mode === "COMPANY" ? "Company workspace" : "Agency workspace",
      text: fillPlaceholders(text, values),
    };
  });
}
