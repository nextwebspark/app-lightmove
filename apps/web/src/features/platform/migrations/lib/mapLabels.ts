import type { MappingKind, MappingRow, MigrationMapping } from "../api/types";
import { formatCount } from "./migrationLabels";

export type MapTab = "fields" | "stages" | "people" | "tags";

export const MAP_TABS: readonly { key: MapTab; label: string }[] = [
  { key: "fields", label: "Fields" },
  { key: "stages", label: "Stages" },
  { key: "people", label: "People" },
  { key: "tags", label: "Tags" },
];

/** Where a person's leftover field can come in (`FieldTarget`). A person custom field has no home yet (F11). */
export const FIELD_OPTIONS: readonly { value: string; label: string }[] = [
  { value: "HEADLINE", label: "Headline" },
  { value: "TITLE", label: "Title" },
  { value: "COMPANY", label: "Company" },
  { value: "EMAIL", label: "Email" },
  { value: "PHONE", label: "Phone" },
  { value: "LINKEDIN", label: "LinkedIn" },
  { value: "LOCATION", label: "Location" },
  { value: "SUMMARY", label: "Summary" },
  { value: "KEEP", label: "Keep in the record only" },
];

export const UNSET = "";
export const UNSET_LABEL = "Choose…";

export function rowsOf(mapping: MigrationMapping, tab: MapTab): MappingRow[] {
  return mapping[tab];
}

/** A tab's count, or what is still to map on it. */
export function tabCount(rows: MappingRow[]): { text: string; isLeft: boolean } {
  const left = rows.filter((row) => row.left).length;
  return left > 0 ? { text: `${left} to map`, isLeft: true } : { text: String(rows.length), isLeft: false };
}

export function progressLabel(mapping: MigrationMapping): string {
  return `Mapped ${mapping.mapped} of ${mapping.total}${mapping.left > 0 ? ` · ${mapping.left} left` : ""}`;
}

export function dryRunTitle(mapping: MigrationMapping): string {
  return mapping.left > 0 ? "Map every status and user first" : "The dry run comes in the next part";
}

/** "41,208 notes · 3,104 tasks", leaving out what a user has none of. */
export function recordsLabel(row: MappingRow): string {
  const parts: string[] = [];
  if (row.count > 0) parts.push(`${formatCount(row.count)} ${row.count === 1 ? "note" : "notes"}`);
  if (row.secondCount > 0) parts.push(`${formatCount(row.secondCount)} ${row.secondCount === 1 ? "task" : "tasks"}`);
  return parts.length > 0 ? parts.join(" · ") : "—";
}

/** A user's and a tag's choice is a target and its detail; one select carries both. */
export function choiceValue(row: MappingRow): string {
  return row.target ? `${row.target}|${row.targetDetail ?? ""}` : UNSET;
}

/** Split at the first bar only: a target never holds one, a tag's label might. */
export function choiceOf(value: string): { target: string; targetDetail: string | null } {
  const bar = value.indexOf("|");
  const target = bar < 0 ? value : value.slice(0, bar);
  const detail = bar < 0 ? "" : value.slice(bar + 1);
  return { target, targetDetail: detail === "" ? null : detail };
}

/**
 * A choice applied to the held mapping before the server answers, so a select never snaps back while it saves. The
 * counts wait for the answer.
 */
export function withChoice(mapping: MigrationMapping, kind: MappingKind, sourceKey: string, target: string,
  targetDetail: string | null): MigrationMapping {
  const tab = TAB_OF_KIND[kind];
  return {
    ...mapping,
    [tab]: mapping[tab].map((row) => (row.sourceKey === sourceKey ? { ...row, target, targetDetail } : row)),
  };
}

/** A choice's answer carries no samples, so the ones already drawn are kept. */
export function withSamplesKept(answer: MigrationMapping, held: MigrationMapping | undefined): MigrationMapping {
  if (!held) return answer;
  const samples = new Map(held.fields.map((row) => [row.sourceKey, row.samples]));
  return { ...answer, fields: answer.fields.map((row) => ({ ...row, samples: samples.get(row.sourceKey) ?? row.samples })) };
}

const TAB_OF_KIND: Record<MappingKind, MapTab> = { FIELD: "fields", STAGE: "stages", USER: "people", TAG: "tags" };
