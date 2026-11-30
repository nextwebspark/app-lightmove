export type MigrationSource =
  | "INVENIAS"
  | "BULLHORN"
  | "CLOCKWORK"
  | "EZEKIA"
  | "THRIVE"
  | "SPREADSHEET"
  | "LINKEDIN_RECRUITER";

/** Where a migration's export is. `FAILED` is a check that could not finish, not a file with problems. */
export type BundleState = "NONE" | "UPLOADING" | "QUEUED" | "CHECKING" | "PASSED" | "PROBLEMS" | "FAILED";

export type BundleProblemCode =
  | "NOT_A_BUNDLE"
  | "UNSAFE_PATH"
  | "DUPLICATE_ENTRY"
  | "MISSING_MANIFEST"
  | "MANIFEST_TOO_LARGE"
  | "UNKNOWN_ENTITY"
  | "MISSING_FILE"
  | "COUNT_MISMATCH"
  | "NOT_JSON"
  | "LINE_TOO_LONG"
  | "MISSING_FIELD"
  | "UNKNOWN_FIELD"
  | "WRONG_TYPE"
  | "NOT_ALLOWED_VALUE"
  | "TOO_SHORT"
  | "TOO_LONG"
  | "BAD_FORMAT"
  | "DUPLICATE_ID"
  | "UNRESOLVED_REFERENCE"
  | "MISSING_ATTACHMENT"
  | "ATTACHMENT_SIZE_MISMATCH"
  | "ATTACHMENT_CHECKSUM_MISMATCH";

/** One problem: a place in the file and what is wrong there, never the value. */
export interface BundleProblem {
  file: string;
  /** 0 for the file as a whole. */
  line: number;
  recordId: string | null;
  code: BundleProblemCode;
  field: string | null;
}

/** Mirrors `BundleReport`. On the list, `problems` is empty and only the counts are sent. */
export interface BundleReport {
  source: MigrationSource | null;
  recordCounts: Record<string, number>;
  /** The first 500. */
  problems: BundleProblem[];
  problemCount: number;
}

/** Mirrors the API's `PlatformMigrationResponse`. A name is null once its person's account is erased. */
export interface Migration {
  id: string;
  ref: string;
  firmWorkspaceId: string;
  firmName: string;
  sandboxWorkspaceId: string | null;
  sandboxName: string | null;
  source: MigrationSource;
  label: string;
  createdByName: string | null;
  createdAt: string;
  bundleState: BundleState;
  bundleFileName: string | null;
  bundleSizeBytes: number | null;
  uploadedByName: string | null;
  uploadedAt: string | null;
  checkedAt: string | null;
  report: BundleReport | null;
  lastStepByName: string | null;
  lastStepAt: string;
}

export interface MigrationFirm {
  id: string;
  name: string;
  slug: string;
}

export interface CreateMigration {
  firmWorkspaceId: string;
  source: MigrationSource;
  label: string;
}

/** How the file is to be sent: `parts` parts of `partSizeBytes`, numbered from 0, under this upload's id. */
export interface BundleUpload {
  uploadId: string;
  partSizeBytes: number;
  parts: number;
}

export type MappingKind = "STAGE" | "USER" | "TAG" | "FIELD";

/** Mirrors `MappingRowResponse`: one source value and its answer. `left` is a row the dry run waits on. */
export interface MappingRow {
  sourceKey: string;
  /** A status or tag as the source names it, a user's name, or a field's key. */
  label: string;
  /** Candidacies of a status, notes a user wrote, people with a tag or a field. */
  count: number;
  /** Tasks a user was given; 0 elsewhere. */
  secondCount: number;
  /** A source user's address, read from the export to match and never kept. */
  email: string | null;
  samples: string[];
  target: string | null;
  targetDetail: string | null;
  matchedByEmail: boolean;
  left: boolean;
  decidedByName: string | null;
  decidedAt: string | null;
}

export interface MappingReasonOption {
  key: string;
  label: string;
}

export interface MappingStatusOption {
  key: string;
  label: string;
  outOfProcess: boolean;
  reasons: MappingReasonOption[];
}

export interface MappingStageOption {
  key: string;
  label: string;
  statuses: MappingStatusOption[];
}

export interface MappingMemberOption {
  userId: string;
  name: string;
}

/** Mirrors `MigrationMappingResponse`. */
export interface MigrationMapping {
  fields: MappingRow[];
  stages: MappingRow[];
  people: MappingRow[];
  tags: MappingRow[];
  stageOptions: MappingStageOption[];
  memberOptions: MappingMemberOption[];
  tagOptions: string[];
  /** Fields past the first 200, which still travel with their records. */
  fieldsNotShown: number;
  mapped: number;
  total: number;
  left: number;
}

export interface MappingChoice {
  kind: MappingKind;
  sourceKey: string;
  target: string;
  targetDetail?: string | null;
}
