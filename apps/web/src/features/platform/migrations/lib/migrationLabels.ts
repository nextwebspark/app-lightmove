import { formatInstantDate, formatInstantDateTime } from "../../../../lib/datetime/format";
import type { BundleProblem, BundleProblemCode, BundleState, Migration, MigrationSource } from "../api/types";

export const MIGRATIONS_PATH = "/platform/migrations";

export const migrationPath = (migrationId: string) => `${MIGRATIONS_PATH}/${encodeURIComponent(migrationId)}`;

export const LABEL_LIMIT = 80;

/** The New migration dialog's order (`PlatformDialogs.dc.html`, `mNewSources`). */
export const SOURCES: readonly { value: MigrationSource; label: string }[] = [
  { value: "BULLHORN", label: "Bullhorn" },
  { value: "INVENIAS", label: "Invenias" },
  { value: "CLOCKWORK", label: "Clockwork" },
  { value: "EZEKIA", label: "Ezekia" },
  { value: "THRIVE", label: "Thrive" },
  { value: "SPREADSHEET", label: "Spreadsheet" },
  { value: "LINKEDIN_RECRUITER", label: "LinkedIn Recruiter" },
];

export function sourceLabel(source: MigrationSource): string {
  return SOURCES.find((option) => option.value === source)?.label ?? source;
}

export type StepKey = "upload" | "check" | "map" | "dryrun" | "review" | "golive";

/** The six steps of one migration. Map onwards ship in Phase 2's later parts, so they draw quiet. */
export const STEPS: readonly { key: StepKey; label: string; isBuilt: boolean }[] = [
  { key: "upload", label: "Upload", isBuilt: true },
  { key: "check", label: "Check", isBuilt: true },
  { key: "map", label: "Map", isBuilt: true },
  { key: "dryrun", label: "Dry run", isBuilt: false },
  { key: "review", label: "Customer review", isBuilt: false },
  { key: "golive", label: "Go live", isBuilt: false },
];

export function stepIndex(step: StepKey): number {
  return STEPS.findIndex((option) => option.key === step);
}

/** The step a migration has reached: Upload until its file has arrived whole, Check until it passes, then Map. */
export function currentStepOf(migration: Migration): StepKey {
  if (migration.bundleState === "NONE" || migration.bundleState === "UPLOADING") return "upload";
  return migration.bundleState === "PASSED" ? "map" : "check";
}

export type StageTone = "plain" | "warning" | "danger" | "live";

const STAGES: Record<BundleState, [string, StageTone]> = {
  NONE: ["Waiting for the export", "plain"],
  UPLOADING: ["Uploading", "plain"],
  QUEUED: ["Checking", "plain"],
  CHECKING: ["Checking", "plain"],
  PASSED: ["Checked", "live"],
  PROBLEMS: ["Problems", "danger"],
  FAILED: ["Check failed", "danger"],
};

/** "Where it is", the list's pill and the page's. */
export function stageOf(migration: Migration): { label: string; tone: StageTone } {
  const [label, tone] = STAGES[migration.bundleState];
  return { label, tone };
}

export function isBeingChecked(migration: Migration): boolean {
  return migration.bundleState === "QUEUED" || migration.bundleState === "CHECKING";
}

const ENTITY_LABELS: Record<string, string> = {
  person: "People",
  candidacy: "Candidacies",
  note: "Notes",
  document: "Documents",
  task: "Tasks",
  email: "Emails",
  meeting: "Meetings",
  company: "Companies",
  client: "Clients",
  client_contact: "Client contacts",
  position: "Positions",
  user: "Users",
  person_contact: "Contact details",
  person_career: "Career history",
  stage_event: "Stage changes",
  assessment: "Assessments",
  list: "Lists",
  list_member: "List members",
  tag: "Tags",
  tagging: "Tags given",
  custom_field: "Custom fields",
  custom_value: "Custom values",
  placement: "Placements",
  consent: "Consents",
  reference: "References",
  off_limits: "Off-limits",
  lead: "Leads",
};

/** The mockup's order first (`mgCounts`): what a reviewer looks for, then the rest as the bundle lists them. */
const COUNT_ORDER = ["person", "candidacy", "note", "document", "task", "email", "company", "user"];

export function entityLabel(entity: string): string {
  return ENTITY_LABELS[entity] ?? entity;
}

export function countsOf(recordCounts: Record<string, number>): { entity: string; label: string; value: string }[] {
  const entities = Object.keys(recordCounts);
  const ordered = [
    ...COUNT_ORDER.filter((entity) => entities.includes(entity)),
    ...entities.filter((entity) => !COUNT_ORDER.includes(entity)),
  ];
  return ordered.map((entity) => ({ entity, label: entityLabel(entity), value: formatCount(recordCounts[entity] ?? 0) }));
}

export function formatCount(count: number): string {
  return count.toLocaleString("en-GB");
}

/** The list's Records cell: "18,233 people · 402,117 notes", or a dash before the check has counted. */
export function recordsSummary(migration: Migration): string {
  const counts = migration.report?.recordCounts;
  if (!counts) return "—";
  const parts: string[] = [];
  if (counts.person !== undefined) parts.push(`${formatCount(counts.person)} people`);
  if (counts.note !== undefined) parts.push(`${formatCount(counts.note)} notes`);
  if (parts.length === 0) {
    const total = Object.values(counts).reduce((sum, count) => sum + count, 0);
    parts.push(`${formatCount(total)} records`);
  }
  return parts.join(" · ");
}

const PROBLEMS: Record<BundleProblemCode, string> = {
  NOT_A_BUNDLE: "Not a zip file",
  UNSAFE_PATH: "A path that leaves the bundle",
  DUPLICATE_ENTRY: "The same file appears twice in the zip",
  MISSING_MANIFEST: "No manifest.json",
  MANIFEST_TOO_LARGE: "The manifest is larger than 1 MB",
  UNKNOWN_ENTITY: "Not a kind of record the format has",
  MISSING_FILE: "The manifest names a file the zip does not hold",
  COUNT_MISMATCH: "The manifest's count is not the number of records",
  NOT_JSON: "Not a JSON record",
  LINE_TOO_LONG: "A record longer than 4 MB",
  MISSING_FIELD: "Missing",
  UNKNOWN_FIELD: "Not a field this record has; put it in extra",
  WRONG_TYPE: "The wrong kind of value",
  NOT_ALLOWED_VALUE: "Not one of the values the field takes",
  TOO_SHORT: "Shorter than the field takes",
  TOO_LONG: "Longer than the field takes",
  BAD_FORMAT: "Not in the field's format: a date and time with its offset, or a date",
  DUPLICATE_ID: "The same id appears twice",
  UNRESOLVED_REFERENCE: "Points at no record in the bundle",
  MISSING_ATTACHMENT: "Its file is not in attachments/",
  ATTACHMENT_SIZE_MISMATCH: "Its file in attachments/ is a different size",
  ATTACHMENT_CHECKSUM_MISMATCH: "Its file in attachments/ has a different checksum",
};

export function problemLabel(code: BundleProblemCode): string {
  return PROBLEMS[code] ?? code;
}

/** The check's report as a CSV: file, line, record, field and the problem. Never a value, as on screen. */
export function problemsCsv(problems: readonly BundleProblem[]): string {
  const cell = (value: string) => (/[",\n]/.test(value) ? `"${value.replace(/"/g, '""')}"` : value);
  const rows = problems.map((problem) =>
    [problem.file, problem.line === 0 ? "" : String(problem.line), problem.recordId ?? "", problem.field ?? "",
      problemLabel(problem.code)]
      .map(cell)
      .join(","),
  );
  return ["File,Line,Record,Field,Problem", ...rows].join("\n") + "\n";
}

export function formatSize(bytes: number): string {
  if (bytes >= 1024 * 1024 * 1024) return `${Number((bytes / (1024 * 1024 * 1024)).toFixed(1))} GB`;
  if (bytes >= 1024 * 1024) return `${Number((bytes / (1024 * 1024)).toFixed(1))} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

/** Under the file's name: its size, and who uploaded it when. */
export function fileFacts(migration: Migration): string {
  const facts: string[] = [];
  if (migration.bundleSizeBytes !== null) facts.push(formatSize(migration.bundleSizeBytes));
  const day = formatInstantDate(migration.uploadedAt);
  if (day) facts.push(`uploaded by ${migration.uploadedByName ?? "a former member"} on ${day}`);
  return facts.join(" · ");
}

export function lastStepAt(migration: Migration): string {
  return formatInstantDateTime(migration.lastStepAt) ?? "—";
}
