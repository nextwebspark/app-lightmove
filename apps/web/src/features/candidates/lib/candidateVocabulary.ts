import { SENIORITY_TOKENS } from "../../../lib/seniority";
import type {
  CandidateGender,
  CandidateMobility,
  CandidateSeniority,
  CandidateSource,
  LocalNational,
} from "../api/types";

/**
 * The wire tokens are what a consultant writes, so they are also the labels. The ladder itself is
 * shared with the position brief — see lib/seniority.ts.
 */
export const CANDIDATE_SENIORITIES: CandidateSeniority[] = SENIORITY_TOKENS;

/**
 * The five periods a mandate offers, shared with the brief's own — see lib/noticePeriod.ts. The
 * label is the stored value; a row may hold something else, which the drawer keeps offered as
 * recorded rather than clearing.
 */
export { NOTICE_PERIODS as CANDIDATE_NOTICE_PERIODS } from "../../../lib/noticePeriod";

/**
 * Local-national status as the Background section offers it (`Position.dc.html`'s LOCAL_NATIONAL). Its blank, Not
 * confirmed, is what no report counts; Not a local national is a status somebody confirmed.
 */
export const LOCAL_NATIONALS: { value: LocalNational; label: string }[] = [
  { value: "uae_national", label: "UAE national" },
  { value: "ksa_national", label: "KSA national" },
  { value: "other_gcc_national", label: "Other GCC national" },
  { value: "not_local_national", label: "Not a local national" },
];

export const LOCAL_NATIONAL_UNSET = "Not confirmed";

export function localNationalLabel(status: LocalNational | null): string | null {
  return LOCAL_NATIONALS.find((option) => option.value === status)?.label ?? null;
}

/**
 * Gender as it reads on screen. Absent is not a fourth value: a profile with nothing recorded shows
 * no gender at all rather than "Unknown", because the report counts those rows as unmeasured.
 */
export const CANDIDATE_GENDERS: { value: CandidateGender; label: string }[] = [
  { value: "female", label: "Female" },
  { value: "male", label: "Male" },
  { value: "other", label: "Other" },
];

export function candidateGenderLabel(gender: CandidateGender | null): string | null {
  return CANDIDATE_GENDERS.find((option) => option.value === gender)?.label ?? null;
}

/**
 * How far an executive would move, as the Compensation editor offers it (`Position.dc.html`'s MOBILITY). Its blank,
 * Not established, is a different fact from `none`, which somebody asked and recorded.
 */
export const CANDIDATE_MOBILITIES: { value: CandidateMobility; label: string }[] = [
  { value: "none", label: "Not open to relocating" },
  { value: "country", label: "Open within the country" },
  { value: "region", label: "Open within the region" },
  { value: "international", label: "Open internationally" },
];

export function candidateMobilityLabel(mobility: CandidateMobility | null | undefined): string | null {
  return CANDIDATE_MOBILITIES.find((option) => option.value === mobility)?.label ?? null;
}

/** Which door a profile came through, in the colours the Companies grid gives the same three sources. */
export const CANDIDATE_SOURCE_STYLES: Record<CandidateSource, { label: string; className: string }> = {
  manual: { label: "Manual", className: "text-u-accent bg-u-accent-tint" },
  csv: { label: "Import", className: "text-u-text2 bg-u-border" },
  extension: { label: "Plugin", className: "text-u-direct bg-u-direct-tint" },
  ai_sourced: { label: "Sourced", className: "text-u-text2 bg-u-border" },
  people_search: { label: "People search", className: "text-u-text2 bg-u-border" },
};
