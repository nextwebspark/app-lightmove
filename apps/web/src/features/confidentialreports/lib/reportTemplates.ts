import { messageForCode, type ApiErrorCode } from "../../../lib/errorCodes";
import type {
  ReportTemplate,
  ReportTemplateSummary,
  TemplateField,
  TemplateIfEmpty,
  TemplateLeftover,
  TemplatePart,
  TemplatePartChange,
  TemplatePartKind,
  TemplateRating,
  TemplateReadFailure,
  TemplateReadStatus,
  TemplateRepeat,
} from "../api/types";
import { confidentialReportsWording } from "../wording";

export const REPORT_TEMPLATES_PATH = "/settings/report-templates";
export const STANDARD_PATH = `${REPORT_TEMPLATES_PATH}/standard`;

export function reviewPathOf(templateId: string): string {
  return `${REPORT_TEMPLATES_PATH}/${encodeURIComponent(templateId)}`;
}

/** How often a template being read is asked again. */
export const READING_POLL_MS = 2000;

/** A Word file, as the picker filters it; the server decides. */
export const WORD_FILES = ".docx,application/vnd.openxmlformats-officedocument.wordprocessingml.document";

const MOST_TEMPLATE_BYTES = 10 * 1024 * 1024;

/** Why a template is refused, and what to do about it. */
export interface TemplateRefusal {
  title: string;
  line: string;
}

const TOO_LARGE: TemplateRefusal = {
  title: "This file is over 10 MB",
  line: messageForCode("REPORT_TEMPLATE_TOO_LARGE"),
};

/** The dialog's own title over the one line every surface shows for the code. */
export const TEMPLATE_REFUSALS: Partial<Record<ApiErrorCode, TemplateRefusal>> = {
  REPORT_TEMPLATE_TOO_LARGE: TOO_LARGE,
  REPORT_TEMPLATE_NOT_WORD: {
    title: "Upload the Word version of this template",
    line: messageForCode("REPORT_TEMPLATE_NOT_WORD"),
  },
  REPORT_TEMPLATE_HAS_MACROS: {
    title: "This file contains macros",
    line: messageForCode("REPORT_TEMPLATE_HAS_MACROS"),
  },
};

/** A file refused before it is sent: only its size can be told here. */
export function templateFileRefusal(file: File): TemplateRefusal | null {
  return file.size > MOST_TEMPLATE_BYTES ? TOO_LARGE : null;
}

/** What a part's "Filled with" picks besides a field: the AI writes it, or the template's own words stay. */
export const AI_WRITES = "custom";
export const KEPT_AS_IS = "kept";
/** Left out of every report: the part's words, and the lines it drops, are taken out of the template. */
export const LEFT_OUT = "removed";

/** What the AI is told for a part it writes, until the admin says better. */
export const DEFAULT_INSTRUCTION = "Write this part from the CV, the record, calls and notes, in the template's language.";

const LONGEST_LABEL = 80;

export const IF_EMPTY_OPTIONS: readonly { value: TemplateIfEmpty; label: string }[] = [
  { value: "hide", label: "Hide the row" },
  { value: "notDisclosed", label: "“Not disclosed”" },
  { value: "blank", label: "Leave blank" },
];

/** The languages a report can be written in; one a template was read in beyond these is shown as its code. */
export const REPORT_LANGUAGES: readonly { value: string; label: string }[] = [
  { value: "en", label: "English" },
  { value: "ar", label: "Arabic" },
  { value: "fr", label: "French" },
  { value: "de", label: "German" },
  { value: "es", label: "Spanish" },
  { value: "it", label: "Italian" },
  { value: "nl", label: "Dutch" },
  { value: "pl", label: "Polish" },
  { value: "pt", label: "Portuguese" },
  { value: "tr", label: "Turkish" },
];

const FIELD_GROUPS: Record<string, string> = {
  report: "Report",
  firm: "Firm",
  position: "Position",
  consultant: "Consultant",
  candidate: "Candidate",
  package: "Package",
  career: "Career",
  education: "Education",
  training: "Training",
  evaluation: "Assessment report",
  competencies: "Competencies",
};

export function isBeingRead(status: TemplateReadStatus | null | undefined): boolean {
  return status === "queued" || status === "reading";
}

/**
 * The fields a part can be filled with, grouped as the picker shows them: a picture only a picture, any other part no
 * picture, and a repeat's own fields only inside that repeat.
 */
export function fieldGroupsFor(part: TemplatePart, fields: TemplateField[]): { label: string; fields: TemplateField[] }[] {
  const groups = new Map<string, TemplateField[]>();
  for (const field of fields) {
    if (field.shape === "repeat" || field.key === AI_WRITES) continue;
    if ((field.shape === "image") !== part.picture) continue;
    if (field.repeat && !part.within.includes(field.repeat)) continue;
    const group = FIELD_GROUPS[field.key.split(".")[0]] ?? "Other";
    groups.set(group, [...(groups.get(group) ?? []), field]);
  }
  return [...groups].map(([label, inGroup]) => ({ label, fields: inGroup }));
}

/** The picker's value for a part as it stands. */
export function filledWithOf(part: TemplatePart): string {
  if (part.kind === "removed") return LEFT_OUT;
  if (part.kind === "static" || part.kind === "unsupported" || !part.field) return KEPT_AS_IS;
  return part.field;
}

/** What a part is changed to when the admin picks `value`, keeping its words, instruction and empty value. */
export function changeFor(
  template: ReportTemplate,
  part: TemplatePart,
  value: string,
  overrides: Partial<Pick<TemplatePartChange, "instruction" | "ifEmpty">> = {},
): TemplatePartChange {
  const base = { version: template.version, ifEmpty: overrides.ifEmpty ?? part.ifEmpty };
  if (value === KEPT_AS_IS) {
    return { ...base, kind: "static", field: null, label: null, instruction: null };
  }
  if (value === LEFT_OUT) {
    return { ...base, kind: "removed", field: null, label: null, instruction: null };
  }
  if (value === AI_WRITES) {
    const wasWritten = part.field === AI_WRITES;
    return {
      ...base,
      kind: "narrative",
      field: AI_WRITES,
      label: (part.label ?? part.asks).slice(0, LONGEST_LABEL),
      instruction: overrides.instruction ?? (wasWritten ? part.instruction : (part.instruction ?? DEFAULT_INSTRUCTION)),
    };
  }
  const field = template.fields.find((each) => each.key === value);
  return { ...base, kind: kindFor(part.kind, field?.shape), field: value, label: null, instruction: null };
}

export interface PartEdit {
  value?: string;
  instruction?: string;
  ifEmpty?: TemplateIfEmpty;
}

/**
 * The change `edit` makes to the part as it stands in `template`. Built when it is sent, not when it is made: a second
 * edit made before the first answers otherwise carried the part as it was before the first, and undid it.
 */
export function changeOf(template: ReportTemplate, part: TemplatePart, edit: PartEdit): TemplatePartChange {
  return changeFor(template, part, edit.value ?? filledWithOf(part), {
    instruction: edit.instruction,
    ifEmpty: edit.ifEmpty,
  });
}

export function partOf(template: ReportTemplate, partId: string): TemplatePart | undefined {
  return template.sections.flatMap((section) => section.parts).find((part) => part.id === partId);
}

/** `next`, a list made from `base`, laid over `latest`: what it added and removed, and nothing it did not touch. */
export function rebased<T>(base: readonly T[], next: readonly T[], latest: readonly T[]): T[] {
  const removed = base.filter((each) => !next.includes(each));
  const added = next.filter((each) => !base.includes(each) && !latest.includes(each));
  return [...latest.filter((each) => !removed.includes(each)), ...added];
}

function kindFor(current: TemplatePartKind, shape: TemplateField["shape"] | undefined): TemplatePartKind {
  if (shape === "image") return "image";
  if (shape === "list") return "list";
  if (shape === "prose") return current === "value" ? "value" : "narrative";
  return current === "narrative" ? "narrative" : "value";
}

/** What the part's row says of it beside the picker. */
export function kindLabelOf(part: TemplatePart): { label: string; tone: "inferred" | "neutral" | "offlimits" } | null {
  if (part.kind === "unsupported") return { label: "Not understood", tone: "offlimits" };
  if (part.field === AI_WRITES) return { label: "AI writes", tone: "inferred" };
  if (part.kind === "static") return { label: "Kept as is", tone: "neutral" };
  if (part.kind === "removed") return { label: "Left out", tone: "neutral" };
  return null;
}

/** A part the AI writes is confirmed only once it has an instruction, and a label to show it under. */
export function needsInstruction(part: TemplatePart): boolean {
  return part.field === AI_WRITES && !part.instruction?.trim();
}

function partsOf(template: ReportTemplate): TemplatePart[] {
  return template.sections.flatMap((section) => section.parts);
}

/** Parts the reading could not place that the admin has not yet kept as written or left out. */
export function notUnderstoodOf(template: ReportTemplate): number {
  return partsOf(template).filter((part) => part.kind === "unsupported" && !part.confirmed).length;
}

/** Lines left as the template has them that wait for the admin to keep or remove. */
export function undecidedLeftoversOf(template: ReportTemplate): TemplateLeftover[] {
  return template.leftovers.filter((leftover) => leftover.decision === null);
}

export function countOfLines(count: number): string {
  return `${count} ${count === 1 ? "line" : "lines"}`;
}

/** What a repeat says of the template's further examples, and of a block nothing inside fills. */
export function repeatLineOf(repeat: TemplateRepeat): string | null {
  if (!repeat.filled) {
    return confidentialReportsWording.text("reportTemplates.nothingInsideIsFilledYet");
  }
  if (repeat.examples === 0) return null;
  if (repeat.examples === 1) {
    return repeat.keepExamples
      ? confidentialReportsWording.text("reportTemplates.oneMoreExampleBlockKept")
      : confidentialReportsWording.text("reportTemplates.oneMoreExampleBlockTakenOut");
  }
  return repeat.keepExamples
    ? confidentialReportsWording.text("reportTemplates.moreExampleBlocksKept", { examples: repeat.examples })
    : confidentialReportsWording.text("reportTemplates.moreExampleBlocksTakenOut", { examples: repeat.examples });
}

export function countOfParts(count: number): string {
  return `${count} ${count === 1 ? "part" : "parts"}`;
}

/** The list row's second line: the file, then where it has got to. */
export function statusLineOf(template: ReportTemplateSummary): string {
  const file = template.fileName ? `${template.fileName} · ` : "";
  if (isBeingRead(template.readStatus)) return `${file}being read`;
  if (template.readStatus === "failed") return `${file}${readFailureOf(template.readFailure).title.toLowerCase()}`;
  if (template.status === "draft") {
    return template.unconfirmed > 0
      ? `${file}${countOfParts(template.unconfirmed)} ${template.unconfirmed === 1 ? "needs" : "need"} you`
      : `${file}ready to publish`;
  }
  return `${file}${countOfParts(template.filled)} filled`;
}

/** Why a reading failed, and what to do about it. */
export function readFailureOf(failure: TemplateReadFailure | null): { title: string; line: string } {
  switch (failure) {
    case "tooLarge":
      return {
        title: "Too long to read",
        line: confidentialReportsWording.text("reportTemplates.theTemplateHasMoreText"),
      };
    case "aiUnavailable":
      return {
        title: "Couldn't be read",
        line: confidentialReportsWording.text("reportTemplates.theAiCouldntBeReached"),
      };
    case "nothingFound":
      return {
        title: "Nothing to fill found",
        line: confidentialReportsWording.text("reportTemplates.noPartOfTheTemplate"),
      };
    case "unreadable":
      return {
        title: "Couldn't be opened",
        line: confidentialReportsWording.text("reportTemplates.saveTheTemplateAgainIn"),
      };
    default:
      return {
        title: "Couldn't be read",
        line: confidentialReportsWording.text("reportTemplates.theReadingStoppedBeforeIt"),
      };
  }
}

/** Each band ends above the one before it and below 10. */
export function bandsAreValid(bands: readonly number[]): boolean {
  return bands.every((band, index) => Number.isFinite(band) && band > (index === 0 ? 0 : bands[index - 1]) && band < 10);
}

export const LONGEST_LEVEL = 60;

/** Level names: at least one, each short; a scale written as its level's name needs every one. */
export function levelsAreValid(levels: readonly string[], style: TemplateRating["style"]): boolean {
  const named = levels.map((level) => level.trim());
  return (
    named.some((level) => level !== "") &&
    named.every((level) => level.length <= LONGEST_LEVEL) &&
    (style !== "word" || named.every((level) => level !== ""))
  );
}

/** Equal bands over 0–10: five levels give 2, 4, 6 and 8. */
export function equalBandsOf(levels: number): number[] {
  return Array.from({ length: Math.max(levels - 1, 0) }, (_, step) => Math.round(((step + 1) * 100) / levels) / 10);
}

const STYLE_LINES: Record<TemplateRating["style"], string> = {
  bar: "drawn as the length of a bar",
  columnMark: "a mark in the level's column",
  word: "the level's name written out",
  symbols: "a run of filled and empty symbols",
};

export function ratingLineOf(rating: TemplateRating): string {
  return `${rating.levels.length} levels · ${STYLE_LINES[rating.style]}`;
}

/** Why Publish waits, or null when it can go ahead. */
export function publishBlockedBy(template: ReportTemplate): string | null {
  if (isBeingRead(template.readStatus)) return confidentialReportsWording.text("reportTemplates.waitForTheReadingTo");
  if (template.readStatus === "failed") return confidentialReportsWording.text("reportTemplates.readItAgainOrReplace");
  const lines = undecidedLeftoversOf(template).length;
  const flagged = template.unconfirmed - lines;
  const confirm = `confirm the ${flagged} flagged ${flagged === 1 ? "part" : "parts"}`;
  const decide = `keep or remove the ${countOfLines(lines)} left from the template`;
  if (flagged > 0 && lines > 0) return `${capitalised(confirm)} and ${decide} to publish`;
  if (flagged > 0) return `${capitalised(confirm)} to publish`;
  if (lines > 0) return `${capitalised(decide)} to publish`;
  return null;
}

function capitalised(line: string): string {
  return line.charAt(0).toUpperCase() + line.slice(1);
}
