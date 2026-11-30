import type { CandidateCompensation } from "../../candidates/api/types";
import { formatNumber } from "../../../lib/format";
import type {
  ConfidentialReport,
  ConfidentialReportDraftPayload,
  DraftEntry,
  DraftField,
  DraftFieldKey,
  ReportValueSource,
} from "../api/types";
import {
  entryPartsOf,
  entryWrittenEdits,
  hasWrittenEdits,
  NO_WRITTEN_EDITS,
  roleTagsOf,
  type WrittenEdits,
} from "./writtenParts";

/** What the researcher did to one value on the review panel: picked an alternative, or wrote it. */
export type FieldEdit = { picked: number } | { value: string };

export type FieldEdits = Partial<Record<DraftFieldKey, FieldEdit>>;

export type EntryList = "career" | "education" | "training";

/** An entry's lines as written on the panel, by its list and position. */
export type EntryEdits = Partial<Record<EntryList, Record<number, string>>>;

export const LONG_FIELDS: ReadonlySet<DraftFieldKey> = new Set(["summary", "brings", "workingStyle", "motivation"]);

/** The server's limits on what the panel sends: the title and the name also name the filed document. */
export const LONGEST_VALUE = 4000;
export function longestOf(key: DraftFieldKey): number {
  if (key === "positionTitle") return 160;
  if (key === "candidateName") return 200;
  return LONGEST_VALUE;
}

export type ChipTone = "neutral" | "cv" | "inferred" | "call" | "you" | "signal";

export interface SourceChipLook {
  label: string;
  tone: ChipTone;
  ai: boolean;
}

/** The chip a value wears: where it came from, or what it waits on. */
export function chipOf(
  source: ReportValueSource,
  from: string | null,
  state: "unsettled" | "empty" | "set",
): SourceChipLook {
  if (state === "unsettled") return { label: "Pick one", tone: "signal", ai: false };
  if (state === "empty") return { label: "Needs input", tone: "signal", ai: false };
  switch (source) {
    case "cv":
      return { label: "CV", tone: "cv", ai: false };
    case "assessment":
      return { label: "Assessment", tone: "inferred", ai: false };
    case "ai":
      return { label: "AI wrote", tone: "inferred", ai: true };
    case "call":
      return { label: callLabelOf(from), tone: "call", ai: false };
    case "you":
      return { label: "You", tone: "you", ai: false };
    case "position":
      return { label: "Position", tone: "neutral", ai: false };
    default:
      return { label: "Record", tone: "neutral", ai: false };
  }
}

/** "Call · 14 Sep 2026, 12:40" → "Call · 14 Sep 2026": the day, without the moment in it. */
function callLabelOf(from: string | null): string {
  if (!from) return "Call";
  const comma = from.indexOf(",");
  return comma > 0 ? from.slice(0, comma) : from;
}

export function valueOf(field: DraftField, edit: FieldEdit | undefined): string {
  if (edit && "picked" in edit) return field.alternatives[edit.picked]?.value ?? "";
  if (edit) return edit.value;
  return field.value ?? "";
}

/** The sources disagree and the researcher has neither picked one nor begun writing their own: the choices show. */
export function isUnsettled(field: DraftField, edit: FieldEdit | undefined): boolean {
  return !field.settled && edit === undefined;
}

/** A disagreement with no value yet, picked or written: Create waits on it, even while its input is being typed in. */
export function isAwaitingValue(field: DraftField, edit: FieldEdit | undefined): boolean {
  return !field.settled && valueOf(field, edit).trim() === "";
}

export function sourceOf(
  field: DraftField,
  edit: FieldEdit | undefined,
): { source: ReportValueSource; from: string | null } {
  if (edit && "picked" in edit) {
    const picked = field.alternatives[edit.picked];
    return { source: picked?.source ?? field.source, from: picked?.from ?? null };
  }
  if (edit) return { source: "you", from: null };
  return { source: field.source, from: field.from };
}

export function stateOf(field: DraftField, edit: FieldEdit | undefined): "unsettled" | "empty" | "set" {
  if (isUnsettled(field, edit)) return "unsettled";
  return valueOf(field, edit).trim() === "" ? "empty" : "set";
}

export function entryText(entries: DraftEntry[], edits: Record<number, string> | undefined, index: number): string {
  return edits?.[index] ?? entries[index].text;
}

/**
 * Only what the researcher touched: a field edited or picked, a list sent whole once any of its entries or their
 * written parts changed, so every untouched value keeps its source on the server, the written parts changed, and the
 * attachments once any was ticked, unticked or moved.
 */
export function payloadOf(
  report: ConfidentialReport,
  fields: FieldEdits,
  entries: EntryEdits,
  attachments: string[] | null = null,
  written: WrittenEdits = NO_WRITTEN_EDITS,
): ConfidentialReportDraftPayload {
  const draft = report.draft;
  const payload: ConfidentialReportDraftPayload = {
    version: report.version ?? 0,
    fields: Object.entries(fields).map(([key, edit]) =>
      edit && "picked" in edit
        ? { key: key as DraftFieldKey, picked: edit.picked }
        : { key: key as DraftFieldKey, value: edit?.value ?? null },
    ),
  };
  if (attachments) payload.attachments = attachments;
  const top = Object.entries(written.top);
  if (top.length > 0) payload.written = top.map(([tag, value]) => ({ tag, role: null, value }));
  if (!draft) return payload;
  for (const list of ["career", "education", "training"] as const) {
    const edited = entries[list] ?? {};
    const writtenEdited = written.entries[list] ?? {};
    const untouched = Object.values(writtenEdited).every((one) => Object.keys(one).length === 0);
    if (Object.keys(edited).length === 0 && untouched) continue;
    const roleTags = roleTagsOf(draft[list]);
    payload[list] = draft[list].map((entry, index) => {
      const text = edited[index] ?? entry.text;
      const parts = entryWrittenEdits(entryPartsOf(entry, text, roleTags), writtenEdited[index]);
      return parts.length > 0 ? { title: entry.title, text, written: parts } : { title: entry.title, text };
    });
  }
  return payload;
}

export function isDirty(fields: FieldEdits, entries: EntryEdits, written: WrittenEdits = NO_WRITTEN_EDITS): boolean {
  return (
    Object.keys(fields).length > 0 ||
    hasWrittenEdits(written) ||
    Object.values(entries).some((edited) => edited !== undefined && Object.keys(edited).length > 0)
  );
}

/** "AED 2,030,000 — base 1,450,000 · bonus 580,000"; null where the record holds no figure. */
export function currentPackageOf(pay: CandidateCompensation | null | undefined): string | null {
  if (!pay) return null;
  const parts: [string, number | null][] = [
    ["base", pay.baseSalary],
    ["bonus", pay.bonus],
    ["allowances", pay.allowances],
    ["LTIP", pay.longTermIncentive],
  ];
  const known = parts.filter((part): part is [string, number] => part[1] !== null);
  if (known.length === 0) return null;
  const total = known.reduce((sum, [, amount]) => sum + amount, 0);
  const currency = pay.currency ? `${pay.currency} ` : "";
  return `${currency}${formatNumber(total)} — ${known.map(([label, amount]) => `${label} ${formatNumber(amount)}`).join(" · ")}`;
}

/** "AED 4,000,000 total (base 1,700,000)", with their own words after it; null where none is recorded. */
export function expectedPackageOf(pay: CandidateCompensation | null | undefined): string | null {
  const expected = pay?.expectations;
  if (!expected || (expected.expectedTotalPackage === null && expected.expectedBaseSalary === null)) return null;
  const currency = pay?.currency ? `${pay.currency} ` : "";
  const figures =
    expected.expectedTotalPackage !== null
      ? `${currency}${formatNumber(expected.expectedTotalPackage)} total${
          expected.expectedBaseSalary !== null ? ` (base ${formatNumber(expected.expectedBaseSalary)})` : ""
        }`
      : `${currency}${formatNumber(expected.expectedBaseSalary ?? 0)} base`;
  return expected.expectedPackageNote ? `${figures} — ${expected.expectedPackageNote}` : figures;
}

/** Short enough that the server's file-name limit never cuts the extension, as Create names the report. */
const LONGEST_FILE_STEM = 200;

/** "Fatima_Al_Mazrouei_Confidential_report_preview.pdf": Create's name for the report, marked as a preview. */
export function previewFileNameOf(candidateName: string): string {
  const stem = candidateName.trim().replace(/\s+/g, "_").slice(0, LONGEST_FILE_STEM);
  return `${stem}_Confidential_report_preview.pdf`;
}

/** A Keep or Create answered so has found the draft gone: expired, or replaced by a new one being made. */
export function isDraftGone(code: string | undefined): boolean {
  return code === "CONFIDENTIAL_REPORT_NOT_READY" || code === "NOT_FOUND";
}

/** The template a report is written in, by name; null for an uploaded one deleted since. */
export function templateNameOf(report: ConfidentialReport): string | null {
  return report.template === "uploaded" ? report.templateName : "Standard";
}
