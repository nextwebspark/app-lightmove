import type { PersonDocumentCategory } from "../../candidates/api/types";

/** A print logo as kept for reports: the name it was uploaded under and its size in pixels. */
export interface ReportPrintLogo {
  fileName: string;
  contentType: string;
  widthPx: number;
  heightPx: number;
  /** Narrower than prints sharp across the cover (600 px). */
  belowPrintWidth: boolean;
}

/** Standard's branding (`GET /report-settings`). */
export interface ReportSettings {
  /** `#RRGGBB`. */
  accentColour: string;
  defaultAccentColour: string;
  showCreditLine: boolean;
  /** Null: reports use the workspace logo, or the firm's name where there is none. */
  printLogo: ReportPrintLogo | null;
  /** Whether the workspace has a logo of its own (General) for reports to fall back on. */
  workspaceLogo: boolean;
  /** Whether a preview can be a PDF here; otherwise it downloads as Word. */
  pdfPreview: boolean;
  /** The document categories a new draft ticks to follow the report in its PDF. */
  defaultAttachments: PersonDocumentCategory[];
  /** Null until an admin first saves. */
  updatedAt: string | null;
}

export interface ReportBrandingChange {
  accentColour: string;
  showCreditLine: boolean;
  defaultAttachments: PersonDocumentCategory[];
}

/** What a preview draws: the branding, never which documents a report attaches. */
export type ReportPreviewBranding = Omit<ReportBrandingChange, "defaultAttachments">;

export type ReportPreviewFormat = "pdf" | "docx";

/** Where a confidential report is (`GET …/confidential-report`); `none` until one is started. */
export type ConfidentialReportStatus = "none" | "queued" | "running" | "review" | "created" | "failed";

export type ConfidentialReportFailure =
  | "cvUnreadable"
  | "aiUnavailable"
  | "processingRestricted"
  | "stoppedUnexpectedly";

/** Where a drafted value came from, as its chip names it. */
export type ReportValueSource = "record" | "position" | "you" | "cv" | "assessment" | "ai" | "call" | "none";

export type DraftFieldKey =
  | "positionTitle"
  | "client"
  | "candidateName"
  | "currentRole"
  | "location"
  | "nationality"
  | "contact"
  | "languages"
  | "noticePeriod"
  | "availableFrom"
  | "mobility"
  | "summary"
  | "brings"
  | "workingStyle"
  | "motivation";

export type DraftNotice = "assessmentDraft" | "cvMayBeOutOfDate" | "noCv" | "aiOff";

/** What a value rests on: where ("CV", "Call · 14 Sep 2026, 12:40") and the words there. */
export interface DraftEvidence {
  from: string;
  quote: string | null;
}

/** One of the values the sources disagree on. */
export interface DraftAlternative {
  source: ReportValueSource;
  from: string;
  value: string;
  quote: string | null;
}

/** One value of the draft; `settled` false while the sources disagree and nobody has picked. */
export interface DraftField {
  key: DraftFieldKey;
  value: string | null;
  source: ReportValueSource;
  from: string | null;
  evidence: DraftEvidence[];
  alternatives: DraftAlternative[];
  settled: boolean;
}

/** A part a firm's own template asks the AI for, written for the whole report or for one entry, or one role in it. */
export interface DraftWrittenPart {
  tag: string;
  label: string;
  /** Inside an employer, the role it is written for; null for the employer as a whole or outside the career. */
  role: number | null;
  value: string | null;
  source: ReportValueSource;
  evidence: DraftEvidence[];
}

/** An employer, a school or a course: its heading and its lines. */
export interface DraftEntry {
  title: string;
  text: string;
  source: ReportValueSource;
  evidence: DraftEvidence[];
  written: DraftWrittenPart[];
}

export interface ConfidentialReportDraft {
  fields: DraftField[];
  career: DraftEntry[];
  education: DraftEntry[];
  training: DraftEntry[];
  notices: DraftNotice[];
  unsettled: number;
  empty: number;
  /** The person's documents ticked to follow the report in its PDF, in order. */
  attachments: string[];
  /** The parts an uploaded template asks for once in the report; empty in Standard. */
  written: DraftWrittenPart[];
}

/** A document a created report's PDF carries: the version pinned at Create, named as it was then. */
export interface ReportAttachment {
  documentId: string;
  versionId: string;
  fileName: string;
  /** False once that version is deleted; the PDF then leaves it out. */
  onFile: boolean;
}

export interface ConfidentialReport {
  status: ConfidentialReportStatus;
  failure: ConfidentialReportFailure | null;
  template: "standard" | "uploaded" | null;
  /** The uploaded template it is written for; null in Standard, or once that template is deleted. */
  templateId: string | null;
  templateName: string | null;
  cvVersionId: string | null;
  version: number | null;
  draft: ConfidentialReportDraft | null;
  /** The person document it was created as; null until it is. */
  documentId: string | null;
  /** What that document's PDF carries after its last page; empty until it is created. */
  attachments: ReportAttachment[];
  updatedAt: string | null;
  /** When a draft in review, or a failed one, expires unless it is changed first; null otherwise. */
  expiresAt: string | null;
}

/**
 * Neither `template` nor `templateId`: the workspace's default. `version` is the report as last read, null for none:
 * a draft there is only replaced by someone who has seen it (`CONFIDENTIAL_REPORT_STALE` otherwise).
 */
export interface StartConfidentialReportPayload {
  template?: "standard";
  templateId?: string;
  cvVersionId: string | null;
  version?: number | null;
}

/** A value as the review panel leaves it: an alternative picked, or the words written. */
export interface DraftFieldEdit {
  key: DraftFieldKey;
  value?: string | null;
  picked?: number;
}

export interface DraftWrittenPartEdit {
  tag: string;
  role: number | null;
  value: string | null;
}

export interface DraftEntryEdit {
  title: string;
  text: string;
  written?: DraftWrittenPartEdit[];
}

/** Fields left out keep their value; a list sent is the whole list. */
export interface ConfidentialReportDraftPayload {
  version: number;
  fields: DraftFieldEdit[];
  career?: DraftEntryEdit[];
  education?: DraftEntryEdit[];
  training?: DraftEntryEdit[];
  /** Document ids, in the order their pages follow the report. */
  attachments?: string[];
  written?: DraftWrittenPartEdit[];
}

// ── Uploaded templates (`/report-templates`) ──

export type ReportTemplateStatus = "draft" | "ready";
export type TemplateReadStatus = "queued" | "reading" | "read" | "failed";
export type TemplateReadFailure = "unreadable" | "tooLarge" | "aiUnavailable" | "nothingFound" | "stoppedUnexpectedly";
export type TemplatePartKind = "value" | "list" | "narrative" | "image" | "static" | "unsupported" | "removed";
export type TemplateIfEmpty = "hide" | "notDisclosed" | "blank";
export type TemplateRatingStyle = "bar" | "columnMark" | "word" | "symbols";
export type TemplateFieldShape = "text" | "prose" | "list" | "repeat" | "image";

/** One uploaded template in the Settings list. */
export interface ReportTemplateSummary {
  id: string;
  name: string;
  status: ReportTemplateStatus;
  language: string;
  isDefault: boolean;
  readStatus: TemplateReadStatus | null;
  readFailure: TemplateReadFailure | null;
  filled: number;
  unconfirmed: number;
  fileName: string | null;
  createdAt: string;
  updatedAt: string;
}

/** A part of a template: what it asks in its own words, what fills it, and whether it waits for an admin. */
export interface TemplatePart {
  id: string;
  asks: string;
  kind: TemplatePartKind;
  /** A catalogue key, or `custom` for a part the AI writes to its instruction. */
  field: string | null;
  fieldLabel: string | null;
  label: string | null;
  instruction: string | null;
  ifEmpty: TemplateIfEmpty;
  guidance: boolean;
  sensitive: boolean;
  /** The repeats it sits in, outermost first, e.g. `career.employers`, `career.employers.roles`. */
  within: string[];
  /** Its paragraph holds a picture a picture field can replace. */
  picture: boolean;
  flagged: boolean;
  confirmed: boolean;
}

export interface TemplateRepeat {
  id: string;
  field: string;
  fieldLabel: string;
  rows: boolean;
  /** The template's further example blocks after the first, taken out of each report unless `keepExamples`. */
  examples: number;
  keepExamples: boolean;
  /** Some part inside it is filled; where none is, each item prints the template's example. */
  filled: boolean;
  flagged: boolean;
  confirmed: boolean;
}

export type TemplateLeftoverReason = "placeholder" | "contact";
export type TemplateLeftoverDecision = "keep" | "remove";

/** A line no part fills that reads like the template's own example; Publish waits until each is kept or removed. */
export interface TemplateLeftover {
  paragraph: string;
  section: string;
  /** Its words, any email or phone taken out. */
  text: string;
  reason: TemplateLeftoverReason;
  decision: TemplateLeftoverDecision | null;
}

export interface TemplateChoice {
  id: string;
  options: string[];
  keep: number;
  flagged: boolean;
  confirmed: boolean;
}

export interface TemplateRating {
  /** Lowest first; a level the template leaves unnamed is "". */
  levels: string[];
  style: TemplateRatingStyle;
  /** The score out of 10 each level from the second starts at. */
  bands: number[];
  examples: boolean;
  /** What the template's rows name. */
  rows: string[];
  flagged: boolean;
  confirmed: boolean;
}

export interface TemplateField {
  key: string;
  label: string;
  shape: TemplateFieldShape;
  repeat: string | null;
  sensitive: boolean;
}

export interface TemplateSection {
  title: string;
  parts: TemplatePart[];
  repeats: TemplateRepeat[];
  choices: TemplateChoice[];
}

/** An uploaded template as the field review page reads it; `version` goes back with every change. */
export interface ReportTemplate {
  id: string;
  name: string;
  status: ReportTemplateStatus;
  language: string;
  isDefault: boolean;
  version: number;
  versionNo: number;
  fileName: string;
  readStatus: TemplateReadStatus;
  readFailure: TemplateReadFailure | null;
  hint: string | null;
  taggedByHand: boolean;
  standardTags: boolean;
  fontWarnings: string[];
  defaultAttachments: PersonDocumentCategory[];
  filled: number;
  unconfirmed: number;
  sections: TemplateSection[];
  rating: TemplateRating | null;
  leftovers: TemplateLeftover[];
  fields: TemplateField[];
  updatedAt: string;
}

export interface TemplatePartChange {
  version: number;
  kind: TemplatePartKind;
  field: string | null;
  label: string | null;
  instruction: string | null;
  ifEmpty: TemplateIfEmpty;
}

export interface ReportTemplateChange {
  name?: string;
  language?: string;
  defaultAttachments?: PersonDocumentCategory[];
}
