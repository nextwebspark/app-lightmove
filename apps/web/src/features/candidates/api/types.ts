import type { CustomFieldValues } from "../../customcolumns/api/types";
import type { NoteFormat } from "../../notes/lib/noteFormat";
import type { TriageCompanyStatus } from "../../triage/api/types";

import type { SeniorityToken } from "../../../lib/seniority";
/**
 * A status key from the workspace's pipeline catalog. The seven built-in keys (identified, contacted,
 * engaged, interested, notInterested, offLimits, outOfScope) are always valid; anything else is a status the
 * workspace added. A candidate holds a status, and its stage is derived from it.
 */
export type CandidateStatus = string;

/** The stage a status sits under, as every read of a candidate carries it. */
export interface CandidatePipelineStage {
  key: string;
  label: string;
  colour: string;
  position: number;
}

/**
 * Distance from the chief executive, the axis a search brief is written in. The same job title means
 * different things in a family holding and a listed multinational; this does not. The two tiers above
 * the executive line are named rather than numbered, because a board seat is a different kind of role
 * and not a distance from the CEO.
 */
/** The shared ladder's wire token — see lib/seniority.ts. This contract speaks the label. */
export type CandidateSeniority = SeniorityToken;

/**
 * Gender, for the report's diversity chapter: a person's own entry. `null` —
 * nobody recorded one — is a different fact from `other`, which somebody did.
 */
export type CandidateGender = "female" | "male" | "other";

/**
 * Whether an executive counts towards a Gulf localisation quota, as the team confirmed it (#1468). `null` is "Not
 * confirmed", which no report counts on either side.
 */
export type LocalNational = "uae_national" | "ksa_national" | "other_gcc_national" | "not_local_national";

/**
 * The team's record of who someone is — staff-only, read and saved on its own route, never on `Candidate`, which a
 * client seat reads. `nationality` is citizenship, an ISO 3166-1 alpha-2 code.
 */
export interface PersonBackground {
  localNational: LocalNational | null;
  nationality: string | null;
  gender: CandidateGender | null;
  /** The person's version, sent back on a save so a teammate's change in between is refused, not overwritten. */
  version: number;
}

export type UpdatePersonBackgroundPayload = Omit<PersonBackground, "version"> & { version: number };

/** The fields `aiInferredFields` can flag as an unreviewed AI suggestion. Never nationality or gender. */
export type CandidateBackgroundField = "yearsExperience" | "seniority";

/** Which door a profile came through. Only `manual` is reachable today. */
export type CandidateSource = "manual" | "csv" | "extension" | "ai_sourced" | "people_search";

/** One post in a career history. Free-text period, because that is the precision sources publish. */
export interface CandidateCareerEntry {
  company: string | null;
  title: string | null;
  period: string | null;
  /** Where the post was held, as research found it; no screen edits it, the drawer carries it back. */
  location?: string | null;
}

/** One school, shaped like a career post and written only by enrichment — no screen edits it yet. */
export interface CandidateEducationEntry {
  school: string | null;
  degree: string | null;
  period: string | null;
}

/**
 * A package as it was quoted, in the currency it was quoted in. Nothing converts it — a rate applied
 * at write time is wrong by the time anyone reads the row.
 */
export interface CandidateCompensation {
  currency: string | null;
  baseSalary: number | null;
  bonus: number | null;
  allowances: number | null;
  longTermIncentive: number | null;
  noticePeriod: string | null;
  /** The allowances itemised. When present they sum to `allowances`, which the server keeps agreeing. */
  allowanceLines: AllowanceLine[];
  /** What the long-term incentive is paid in; `none` is a recorded "no LTIP" and only ever alone. */
  longTermIncentiveTypes: LongTermIncentiveType[];
  /** What a move would take, in `currency` like the package. Null on a client seat's read, which never draws it. */
  expectations: CandidateMoveExpectations | null;
}

/** Each figure null where it is not established, never nought. */
export interface CandidateMoveExpectations {
  expectedBaseSalary: number | null;
  expectedTotalPackage: number | null;
  /** Their expectations in their own words, one line. */
  expectedPackageNote: string | null;
  /** Null is not established; `none` is a recorded "not open to relocating". */
  mobility: CandidateMobility | null;
  /** Where, or what would make a move work. */
  mobilityNote: string | null;
  /** When they could start, as they put it: "Jan 2027", "Immediately". */
  availableFrom: string | null;
}

export type CandidateMobility = "none" | "country" | "region" | "international";

export interface AllowanceLine {
  label: string | null;
  amount: number | null;
}

export type LongTermIncentiveType = "options" | "rsus" | "cash" | "none";

/**
 * One executive mapped for a mandate.
 *
 * <p>`triageCompanyId` is the mandate's own company row, and it is null for someone whose employer is
 * not in the universe. `companyName` is carried either way: it is the employer snapshotted when the
 * row was written, so it renders identically after that company has been removed from the mandate.
 */
export interface Candidate {
  id: string;
  triageCompanyId: string | null;
  companyName: string | null;
  fullName: string;
  title: string | null;
  seniority: CandidateSeniority | null;
  status: CandidateStatus;
  statusLabel?: string;
  statusColour?: string;
  /** Their status is a way out of the process: Inactive on the board, approached no more. */
  statusOutOfProcess?: boolean;
  pipelineStage?: CandidatePipelineStage;
  statusChangedAt?: string;
  /** Whether a client seat on the position sees this executive. */
  clientVisible?: boolean;
  /** The Companies stage they are listed at — their own since #903, their company's when filed. */
  triageStatus?: TriageCompanyStatus;
  linkedinUrl: string | null;
  locationCountry: string | null;
  locationCity: string | null;
  yearsExperience: number | null;
  /** Which of yearsExperience/seniority hold a value AI proposed, not yet reviewed. */
  aiInferredFields: CandidateBackgroundField[];
  summary: string | null;
  compensation: CandidateCompensation;
  career: CandidateCareerEntry[];
  languages: string[];
  /** Enrichment's, not the drawer's: empty until research has run, and never part of a save. */
  education: CandidateEducationEntry[];
  skills: string[];
  source: CandidateSource;
  sourceUrl: string | null;
  /** This mandate's own extra columns for this person, keyed by each column's `fieldKey`. */
  customFields: CustomFieldValues;
  addedAt: string;
  /** When enrichment last filled this profile in; null while research is pending or off. */
  enrichedAt: string | null;
  contacts: CandidateContacts;
  /** The workspace's person this row maps — one id on every mandate that holds them. */
  personId: string;
  /** The plugin read this person off that page, so the server refuses a retyped URL. */
  linkedinUrlLocked: boolean;
  /** `companyName`'s logo, from its company row or research; null for neither. */
  companyLogoUrl?: string | null;
}

/** Which door one contact value came through — the row's three doors plus the lookup provider. */
export type ContactSource = "manual" | "csv" | "extension" | "contactout";

/**
 * One address the mandate knows. `kind` and `verified` are only ever what the provider said — null
 * and false for anything a person typed, and for an address the provider listed without saying.
 */
export interface CandidateEmail {
  address: string;
  kind: "work" | "personal" | null;
  verified: boolean;
  status: string | null;
  source: ContactSource;
  foundAt: string;
  /** Someone chose it as the one to reach them on; with none chosen the first listed stands in. */
  primary?: boolean;
}

/** One number the mandate knows, spelled as it arrived. `kind` only where a person tagged it. */
export interface CandidatePhone {
  number: string;
  kind: "work" | "personal" | null;
  verified: boolean;
  status: string | null;
  source: ContactSource;
  foundAt: string;
  /** As on {@link CandidateEmail}. */
  primary?: boolean;
  /** The server's international reading (docs/candidate-crm.md); null where the number cannot be read as one. */
  international?: string | null;
  e164?: string | null;
  callingCode?: string | null;
  countrySource?: PhoneCountrySource | null;
  lineType?: PhoneLineType | null;
}

export type PhoneCountrySource = "given" | "location" | "workspace";
export type PhoneLineType = "mobile" | "landline" | "service" | "unknown";

/** One email or phone as the Contact section or the Add form states it. */
export interface ContactEntryInput {
  value: string;
  kind: "work" | "personal" | null;
  verified: boolean;
  /** The Contact section's choice of the one to reach them on; the other doors leave it unread. */
  primary?: boolean;
}

/** The Contact section's save: both channels, replaced wholesale by what is listed. */
export interface SaveContactsPayload {
  emails: ContactEntryInput[];
  phones: ContactEntryInput[];
}

/**
 * Every email and phone known for the person, the first of each the primary, and when each channel was last looked up.
 * The timestamps decide what is offered: null is worth pressing; set with no row means asking again buys the same.
 */
export interface CandidateContacts {
  emails: CandidateEmail[];
  phones: CandidatePhone[];
  emailsLookedUpAt: string | null;
  phonesLookedUpAt: string | null;
  /** The provider that answered the lookups, for the "Found via" line. */
  source: string | null;
}

export interface CandidatesPage {
  candidates: Candidate[];
  totalCount: number;
  page: number;
  size: number;
  /** Who filed each executive, by candidate id: the Companies grid's staff read alone, null for a client seat. */
  addedBy?: Record<string, AddedBy> | null;
}

/** A colleague who filed someone into a position. */
export interface AddedBy {
  userId: string;
  name: string | null;
  avatarUrl: string | null;
}

/**
 * What the drawer submits, for both an add and an edit. The server replaces the whole profile with it,
 * so an omitted field is a cleared field — which is what the drawer means, because it holds every one.
 */
export interface SaveCandidatePayload {
  /** The Add form's LinkedIn lookup found this profile: the save files that research. */
  lookedUpProfile?: boolean;
  /** Why they left, for an add straight to a way out that offers reasons. */
  exitReasonId?: string;
  exitNote?: string | null;
  triageCompanyId?: string | null;
  fullName: string;
  title?: string;
  seniority?: CandidateSeniority;
  status?: CandidateStatus;
  /** Ignored by the server when `triageCompanyId` names one of the mandate's companies. */
  employerName?: string;
  /** The Add form's contacts. A profile edit never sends them: the Contact section has its own write. */
  emails?: ContactEntryInput[];
  phones?: ContactEntryInput[];
  linkedinUrl?: string;
  locationCountry?: string;
  locationCity?: string;
  yearsExperience?: number;
  summary?: string;
  /** Filed as a general note on the person about this position; never read back on the row. */
  note?: string;
  compensation?: Partial<CandidateCompensation>;
  career?: CandidateCareerEntry[];
  languages?: string[];
  /** Omitted leaves every custom column alone; a blank value clears that one column. */
  customFields?: CustomFieldValues;
  /** Sent only by the Background section's save: its AI-proposed values are now reviewed. */
  confirmBackground?: boolean;
  /** The possible-duplicate dialog's "add a different person". Read on a hand-typed add only. */
  addAsNewPerson?: boolean;
  /** The same dialog's "add them here": file this workspace person. Read on a hand-typed add only. */
  existingPersonId?: string;
}

/** What a note records, as the composer offers it. */
export type PersonNoteKind = "general" | "call" | "meeting" | "email" | "linkedin" | "whatsapp";

/** How a logged call (the first four) or WhatsApp message (the last two) went (V224). */
export type NoteOutcome = "connected" | "voicemail" | "no_answer" | "wrong_number" | "sent" | "replied";

/** The newest call anyone on the team logged with the person, on any position. Staff-only; never the words. */
export interface LastCall {
  at: string;
  outcome: NoteOutcome | null;
  byUserId: string;
  /** Null once the author has left. */
  byName: string | null;
}

/**
 * A note on a workspace person. Staff-only: one about a position is read there alone, one about no position
 * on every position, and the workspace's Candidates page reads them all.
 */
export interface PersonNote {
  id: string;
  kind: PersonNoteKind;
  body: string;
  /** How `body` is to be read: as typed, or the editor's Markdown. */
  format: NoteFormat;
  pinned: boolean;
  /** The position the note is about, or null for a note about the person. */
  projectId: string | null;
  projectTitle: string | null;
  authorUserId: string;
  authorName: string | null;
  authorAvatarUrl: string | null;
  createdAt: string;
  editedAt: string | null;
  editedByName: string | null;
  /** Whether the viewer may change or remove it: its author, or a workspace admin. */
  editable: boolean;
  /** When the call, message or meeting happened; for a plain note, when it was written. */
  occurredAt?: string;
  title?: string | null;
  /** The calendar meeting a meeting's notes are about. */
  meetingId?: string | null;
  /** The Notetaker recording they are about, where the calendar no longer holds its meeting. */
  recordingId?: string | null;
  /** How the call or WhatsApp message went; with one the body may be empty. */
  outcome?: NoteOutcome | null;
  /** It proves a consent answer still standing (V280): kept as written, so `editable` is false. */
  lockedAsConsentProof?: boolean;
  /** The answer it proves, where it is a consent proof (V280). */
  consentProof?: "all_roles" | "this_role" | "declined" | null;
}

export interface WritePersonNotePayload {
  kind: PersonNoteKind;
  body: string;
  /** How `body` is written; plain when left out. */
  format?: NoteFormat;
  /** Read on the workspace's routes only: the position the note is about, or none. */
  projectId?: string | null;
  /** Read on a position's routes only: the note is about the person, read on every position. */
  allPositions?: boolean;
  /** When a logged call, message or meeting happened; now when left out. Never on a plain note. */
  occurredAt?: string | null;
  title?: string | null;
  /** A meeting's notes: the calendar meeting they are about, whose start and title they take. */
  meetingId?: string | null;
  /** Or the Notetaker recording, for a call known only from it; never with a `meetingId`. */
  recordingId?: string | null;
  /** A call's or WhatsApp log's outcome; an edit that leaves it out keeps it, and `""` clears it. */
  outcome?: NoteOutcome | "" | null;
}

/** An edit: a body left out keeps the words held, as an outcome left out keeps the outcome. */
export type RevisePersonNotePayload = Omit<WritePersonNotePayload, "body"> & { body?: string };

/** Why a mandate's candidate left the process. Staff-only: never on `Candidate`, which a client seat reads. */
export interface CandidateExitReason {
  candidateId: string;
  reasonId: string;
  label: string;
  note: string | null;
  /** The reason asks for a note (Other), so a held one is corrected with it. */
  requiresNote: boolean;
  /** Retired after it was given: kept on them, offered no more. */
  retired: boolean;
  setAt: string | null;
  setByUserId: string | null;
  setByName: string | null;
}

/** The reason a move out of process is given, and its note where the reason asks for one. */
export interface ExitReasonChoice {
  reasonId: string;
  note: string | null;
}

/** One mandate a person is mapped on, with that mandate's status and who filed them there. */
export interface PersonPosition {
  candidateId: string;
  projectId: string;
  positionTitle: string | null;
  status: CandidateStatus;
  statusLabel?: string;
  statusColour?: string;
  pipelineStage?: CandidatePipelineStage;
  statusChangedAt?: string;
  addedByUserId: string;
  addedByName: string | null;
  addedAt: string;
  source: CandidateSource;
  /** Whether the viewer may move this mapping's status: they hold the position's WORK_EXECUTE. */
  workable: boolean;
  positionArchived?: boolean;
  /** Why they left this position's process; absent while in process or when nobody has said. */
  exitReason?: CandidateExitReason | null;
}

/** How someone on the team reached a person; the server's `ApproachKind` names. */
export type ApproachKind =
  | "EMAILED"
  | "REPLIED"
  | "WHATSAPP_REPLIED"
  | "IN_SEQUENCE"
  | "CALL_LOGGED"
  | "LINKEDIN_LOGGED"
  | "WHATSAPP_LOGGED"
  | "MEETING_LOGGED"
  | "EMAIL_LOGGED";

/**
 * One approach: who, how, when and for which position — never the words. On a position the caller does not work on
 * as staff, `positionHidden` is set and its id and title never arrive.
 */
export interface ApproachTouch {
  kind: ApproachKind;
  byUserId: string | null;
  byName: string | null;
  at: string;
  projectId: string | null;
  positionTitle: string | null;
  samePosition: boolean;
  byYou: boolean;
  positionHidden: boolean;
  /** How a logged call or WhatsApp message went; null for anything else. */
  outcome: NoteOutcome | null;
}

/**
 * Another position mapping the person, and where they stand on it. On one the caller does not work on as staff
 * (`visible` false) only the stage and whether they are in process arrive.
 */
export interface ApproachPosition {
  projectId: string | null;
  positionTitle: string | null;
  statusLabel: string | null;
  statusColour: string | null;
  stageLabel: string;
  inProcess: boolean;
  placed: boolean;
  addedByName: string | null;
  statusChangedAt: string | null;
  visible: boolean;
}

/**
 * Recently approached: CAUTION is amber (a teammate reached them inside the window, or they are in process elsewhere),
 * INFO a quiet line (an older approach, or out of process elsewhere). Neither blocks anything.
 */
export interface RecentApproach {
  tier: "NONE" | "INFO" | "CAUTION";
  windowDays: number;
  /** Inside the window, a reply first, then newest first. */
  touches: ApproachTouch[];
  elsewhere: ApproachPosition[];
  /** The newest approach before the window, only when none is inside it. */
  lastApproach: ApproachTouch | null;
}

/** The kinds of line a person's history holds; the server's `PersonActivityKind` names. */
export type PersonActivityKind =
  | "ADDED_TO_POOL"
  | "MAPPED"
  | "UNMAPPED"
  | "STATUS_CHANGED"
  | "EXIT_REASON_CHANGED"
  | "TRIAGE_STATUS_CHANGED"
  | "NEXT_ACTION_SET"
  | "CLIENT_VISIBILITY_CHANGED"
  | "PROFILE_EDITED"
  | "CONTACTS_EDITED"
  | "CONTACT_FOUND"
  | "RESEARCHED"
  | "AI_ASSESSED"
  | "ASSESSMENT_REVIEWED"
  | "UPDATED_FROM_CALL"
  | "NOTE_ADDED"
  | "NOTE_EDITED"
  | "NOTE_REMOVED"
  | "NOTE_RESTORED"
  | "TAGGED"
  | "UNTAGGED"
  | "OWNER_CHANGED"
  | "DO_NOT_CONTACT_SET"
  | "DO_NOT_CONTACT_CLEARED"
  | "PROCESSING_RESTRICTED"
  | "PROCESSING_RESTRICTION_LIFTED"
  | "OUTREACH_ENROLLED"
  | "EMAIL_SENT"
  | "EMAIL_REPLIED"
  | "OUTREACH_STOPPED"
  | "MEETING_BOOKED"
  | "MEETING_RESCHEDULED"
  | "MEETING_CANCELLED"
  | "DOCUMENT_ADDED"
  | "DOCUMENT_VERSION_ADDED"
  | "DOCUMENT_REMOVED"
  | "DOCUMENT_VERSION_REMOVED"
  | "TASK_CREATED"
  | "TASK_COMPLETED"
  | "TASK_REOPENED"
  | "TASK_REASSIGNED"
  | "TASK_CANCELLED"
  | "LAWFUL_BASIS_CHANGED"
  | "PRIVACY_NOTICE_SENT"
  | "PRIVACY_NOTICE_MARKED"
  | "PRIVACY_NOTICE_FAILED"
  | "PRIVACY_OBJECTED"
  | "PRIVACY_REQUEST_RECEIVED"
  | "PRIVACY_OPTED_OUT"
  | "OBJECTION_RECORDED"
  | "CONSENT_REQUESTED"
  | "CONSENT_REQUEST_FAILED"
  | "CONSENT_ANSWERED"
  | "CONSENT_EXPIRED";

/** The timeline's filter chips, as the server's `TimelineGroup` tokens. */
export type TimelineGroup = "positions" | "notes" | "contacts" | "profile" | "tags" | "documents";

export interface PersonTimelineEntry {
  id: number;
  kind: PersonActivityKind;
  occurredAt: string;
  actorUserId: string | null;
  actorName: string | null;
  actorAvatarUrl: string | null;
  personId: string;
  personName: string | null;
  projectId: string | null;
  projectTitle: string | null;
  /** An allowlist: door, from/to, channel, found, vendor, noteId, kind, … — every value a string. */
  details: Record<string, string>;
  /** The note's opening words while it exists; null once removed. */
  noteExcerpt: string | null;
  /** When the note was last edited and by whom; null while it stands as written, or once removed. */
  noteEditedAt: string | null;
  noteEditedByName: string | null;
  /** A profile save's or a call's changes, each field old and new; absent or empty on every other line. */
  changes?: FieldChange[];
}

/** One field a save changed. Both values null means only that it changed is kept (a career history edited in place). */
export interface FieldChange {
  field: string;
  from: string | null;
  to: string | null;
}

export interface PersonTimelinePage {
  entries: PersonTimelineEntry[];
  nextCursor: number | null;
}

/** The six swatches a tag is drawn in; palette roles, so the theme decides the shade. */
export type CandidateTagColour = "green" | "accent" | "neutral" | "violet" | "adjacent" | "inferred";

/** One of the workspace's own labels on its people. */
export interface CandidateTag {
  id: string;
  label: string;
  colour: CandidateTagColour;
  retired: boolean;
  /** How many of the workspace's people hold it. */
  holders: number;
}

export type PoolView =
  | "all"
  | "mine"
  | "active"
  | "unplaced"
  | "not_notified"
  | "notice_outdated";
export type PoolSortField =
  | "name"
  | "title"
  | "company"
  | "location"
  | "experience"
  | "seniority"
  | "added"
  | "positions"
  | "activity";
export type PoolPresence = "yes" | "no";
export type PoolContactFilter = "email" | "phone" | "none";
export type PoolExperienceBand = "lt5" | "5to10" | "10to15" | "15to20" | "20plus" | "unknown";
/** Cumulative windows ("month" includes "week"); `older` is past the quarter, `never` nothing recorded. */
export type PoolRecencyBand = "week" | "month" | "quarter" | "older" | "never";

/** What the Candidates page asks of the pool. An empty value is no filter; the values of one list are any-of. */
export interface PoolFilters {
  q: string;
  view: PoolView;
  name: string;
  title: string;
  company: string;
  tagIds: string[];
  positions: string[];
  /** Status keys; a person matches with a position at any of them, or at any status of a ticked stage. */
  statuses: string[];
  pipelineStages: string[];
  /** User ids, and "nobody" for people nobody owns. */
  owners: string[];
  countries: string[];
  linkedin: PoolPresence[];
  contacts: PoolContactFilter[];
  experience: PoolExperienceBand[];
  activity: PoolRecencyBand[];
  /** Seniority tokens, and "none" for people with none recorded. */
  seniorities: string[];
  sources: CandidateSource[];
  added: PoolRecencyBand[];
  doNotContact: PoolPresence[];
  /** Where their consent answers stand across every position (V280); the values are any-of. */
  consent: PoolConsentFilter[];
  sort: PoolSortField;
  direction: "asc" | "desc";
}

export interface PoolRow {
  personId: string;
  fullName: string;
  title: string | null;
  companyName: string | null;
  /** The position's company row's logo, else research's; null draws an initial. */
  companyLogoUrl: string | null;
  locationCity: string | null;
  locationCountry: string | null;
  linkedinUrl: string | null;
  /** When research last landed; null for someone never researched, who has no photo. */
  enrichedAt: string | null;
  doNotContact: boolean;
  yearsExperience: number | null;
  seniority: CandidateSeniority | null;
  source: CandidateSource;
  /** When they were first added to the workspace. */
  createdAt: string;
  /** Posts in their recorded career. */
  careerRoles: number;
  /** Which channels the contact ledger holds; the values stay in the drawer. */
  hasEmail: boolean;
  hasPhone: boolean;
  /** Most recently added first. */
  positions: PersonPosition[];
  tagIds: string[];
  ownerUserId: string | null;
  lastActivity: PersonTimelineEntry | null;
  /** Their consent colour (#1475); null while data protection is off. */
  consentTone: ConsentStandingTone | null;
}

export interface PoolPage {
  people: PoolRow[];
  totalCount: number;
  /** The privacy views' counts are answered in camelCase (`notNotified`); `poolApi` folds them into the views' keys. */
  viewCounts: Record<PoolView, number>;
  poolSize: number;
  countries: string[];
}

export interface DoNotContact {
  reason: string | null;
  setByUserId: string | null;
  setByName: string | null;
  setAt: string | null;
}

/** Why processing of a person is restricted (GDPR Art. 18), and who restricted it. */
export interface ProcessingRestriction {
  reason: string;
  restrictedByUserId: string | null;
  restrictedByName: string | null;
  restrictedAt: string;
  /** Whoever restricted them, or an admin, as the server decides. */
  mayLift: boolean;
}

export type LawfulBasis = "legitimate_interest" | "consent" | "contract";
export type PrivacyNoticeChannel = "privacy_email" | "outreach_email" | "marked_by_hand";

export type PrivacyNoticeSkipReason =
  | "no_email"
  | "do_not_contact"
  | "suppressed"
  | "processing_restricted"
  | "recently_notified"
  | "daily_cap";

export interface BulkPrivacyNoticeResult {
  sent: number;
  skipped: { personId: string; reason: PrivacyNoticeSkipReason }[];
}

/** The drawer's Privacy row (#923): the basis in force and when, and how, the person was last told. */
export interface PersonPrivacy {
  lawfulBasis: LawfulBasis;
  /** True while the person follows the workspace's default rather than a basis recorded on them. */
  basisIsDefault: boolean;
  basisSetByName: string | null;
  basisSetAt: string | null;
  notifiedAt: string | null;
  noticeChannel: PrivacyNoticeChannel | null;
  /**
   * The firm's notice version they were last told under (#1474), or Uncava's standard notice edition; null where the
   * firm had its own link and no published version then.
   */
  noticeVersion: string | null;
  /** The version in force now, the standard notice's edition included; null on an own link with no version. */
  currentNoticeVersion: string | null;
  /** When their own stop link set the do not contact that stands now; null otherwise. */
  optedOutAt: string | null;
  /** One row per purpose asked about or answered (#1267); a purpose never asked has none. */
  consents: PersonConsent[];
  /** Their basis in force is Consent, but no consent to keep them on file, or for a position, is in force. Warns. */
  consentWarning: boolean;
  /** Their consent colour, and when the retention review lists them from (#1475); null outside consent mode. */
  standing: ConsentStanding | null;
}

export type ConsentStandingTone = "do_not_contact" | "keep_on_file" | "for_a_position" | "asked" | "no_consent";

/** The Consent filter's tokens (V280): a yes for all roles, for named roles only, nothing, an open ask, a no. */
export type PoolConsentFilter = "all_roles" | "named_roles" | "none" | "asked" | "declined";

export interface ConsentStanding {
  tone: ConsentStandingTone;
  /** The day the retention review lists them from once nothing holds them; null while an open position does. */
  reviewFrom: string | null;
  heldWhileOpen: boolean;
  /** Where their answers leave them across every position (V280). */
  choice: ConsentChoiceStanding;
  /** The positions a yes to named roles stands on. */
  thisRolePositionIds: string[];
}

/**
 * The answer a colleague records (V280): yes to every role (kept on file), yes to the named roles only, a no that
 * stops all contact, or none, taking back a yes recorded by mistake.
 */
export type ConsentChoice = "all_roles" | "this_role" | "declined" | "none";

/** Where a person's answers leave them; a no outranks a yes to every role, then named roles, then an open request. */
export type ConsentChoiceStanding = "declined" | "all_roles" | "this_role" | "asked" | "none";

/** `PUT /candidates/{personId}/consent`: the choice, and the note and consent evidence files that prove it. */
export interface RecordConsentChoicePayload {
  choice: ConsentChoice;
  /** The positions it is about; at least one for `this_role`. */
  projectIds?: string[];
  note: {
    /** Also how the answer came: a call, a meeting, an email, a message, or written down. */
    kind: PersonNoteKind;
    /** Markdown; may hold the evidence's pictures and files. */
    body: string;
    /** When they answered; now when left out. */
    occurredAt?: string;
  };
  /** Their consent evidence documents, at most 10. */
  documentIds?: string[];
  /** Emails them a confirmation of a yes. */
  emailCopy?: boolean;
}

/** One candidate's standing on a position (V280); the deciding answer's fields are null where none decides. */
export interface PositionConsentRow {
  candidateId: string;
  personId: string;
  standing: ConsentChoiceStanding;
  answeredAt: string | null;
  channel: ConsentChannel | null;
  /** When a yes runs out, or an open request lapses; null for a yes lasting while the position is open. */
  endsAt: string | null;
  /** The note proving the deciding answer. */
  noteId: string | null;
}

export interface PositionConsents {
  /** False: the firm does not track consent, so nothing is drawn. */
  trackConsent: boolean;
  rows: PositionConsentRow[];
}

export type ConsentPurpose = "keep_on_file" | "mandate" | "share_with_client" | "marketing";
/** How an answer reached the firm (#1474); `privacy_page` is the person's own page, never recorded by hand. */
export type ConsentChannel = "privacy_page" | "email" | "phone" | "meeting" | "message" | "in_writing";
/** `cleared`: an answer recorded by mistake and taken back (V280), which was never given. */
export type ConsentStatus = "requested" | "given" | "declined" | "withdrawn" | "expired" | "cleared";
export type ConsentAnswer = "given" | "declined" | "withdrawn";

/** Where one purpose stands for a person (#1267). `requestOpenUntil` is set while a request, or a renewal, waits. */
export interface PersonConsent {
  id: string;
  purpose: ConsentPurpose;
  projectId: string | null;
  status: ConsentStatus;
  requestedAt: string | null;
  requestedByName: string | null;
  requestOpenUntil: string | null;
  answeredAt: string | null;
  answeredVia: "page" | "by_hand" | null;
  validUntil: string | null;
  clientNamed: boolean;
  channel: ConsentChannel | null;
  /** One of the person's documents proving a recorded answer (#1474); staff-only, as the drawer is. */
  evidenceDocumentId: string | null;
  /** Their words, proving a recorded answer. */
  evidenceText: string | null;
  /** The firm's notice version the person had when they answered. */
  noticeVersion: string | null;
  /** The note proving a choice recorded since V280. */
  evidenceNoteId: string | null;
  /** Their consent evidence files proving a choice recorded since V280. */
  evidenceDocumentIds: string[];
}

export type ConsentRequestSkipReason =
  | "no_email"
  | "do_not_contact"
  | "suppressed"
  | "processing_restricted"
  | "already_given"
  | "recently_asked"
  | "daily_cap";

export interface BulkConsentRequestResult {
  sent: number;
  skipped: { personId: string; reason: ConsentRequestSkipReason }[];
}

/** A workspace person as the Candidates drawer reads them. Staff-only. */
export interface PersonRecord {
  personId: string;
  fullName: string;
  title: string | null;
  companyName: string | null;
  companyLogoUrl?: string | null;
  seniority: CandidateSeniority | null;
  linkedinUrl: string | null;
  enrichedAt: string | null;
  locationCity: string | null;
  locationCountry: string | null;
  /** The pool is staff-only, so its drawer reads the team's background record. */
  localNational: LocalNational | null;
  /** Citizenship, an ISO 3166-1 alpha-2 code. */
  nationality: string | null;
  gender: CandidateGender | null;
  yearsExperience: number | null;
  summary: string | null;
  compensation: CandidateCompensation;
  career: CandidateCareerEntry[];
  contacts: CandidateContacts;
  positions: PersonPosition[];
  ownerUserId: string | null;
  doNotContact: DoNotContact | null;
  /** Null unless processing is restricted: nothing uses the person until it is lifted. */
  processingRestriction: ProcessingRestriction | null;
  /** The lawful basis in force, and whether and how the person was told (#923). */
  privacy: PersonPrivacy;
  tagIds: string[];
  source: CandidateSource;
  addedAt: string;
  addedByUserId: string | null;
  addedByName: string | null;
  /** What research vendors said beyond the profile, laid together; null for someone never researched. */
  research?: PersonResearchDetails | null;
  /** When a research vendor itself last read the profile. */
  researchSeenAt?: string | null;
}

/** A career post as research described it, with the text the person wrote about it. */
export interface PersonResearchedRole {
  company: string | null;
  title: string | null;
  period: string | null;
  location: string | null;
  description: string;
}

export interface PersonLink {
  label: string;
  url: string;
}

/** A certification, publication, project, award, membership, course, patent, recommendation or post, as research gave it. */
export interface PersonProfileItem {
  title: string;
  subtitle: string | null;
  period: string | null;
  url: string | null;
  description: string | null;
}

/** What research said beyond the profile. Staff-only: the Strategy preview and the person record carry it. */
export interface PersonResearchDetails {
  headline: string | null;
  industry: string | null;
  jobFunction: string | null;
  seniority: string | null;
  workStatus: string | null;
  followers: number | null;
  connections?: number | null;
  influencer?: boolean | null;
  recommendationsCount?: number | null;
  updatedAt: string | null;
  links: PersonLink[];
  certifications: PersonProfileItem[];
  publications: PersonProfileItem[];
  projects: PersonProfileItem[];
  volunteering: PersonProfileItem[];
  honorsAndAwards?: PersonProfileItem[];
  organizations?: PersonProfileItem[];
  courses?: PersonProfileItem[];
  patents?: PersonProfileItem[];
  recommendations?: PersonProfileItem[];
  posts?: PersonProfileItem[];
  roles?: PersonResearchedRole[];
  languages?: { name: string; proficiency: string | null }[];
  similarProfileSlugs?: string[];
  alsoViewedSlugs?: string[];
  /** Whether a vendor holds each kind of contact — flags only, free; finding one is a paid lookup. */
  contactAvailability: { personalEmail: boolean; workEmail: boolean; phone: boolean } | null;
  company: {
    website: string | null;
    domain: string | null;
    industry: string | null;
    type?: string | null;
    size: string | null;
    employees?: number | null;
    country: string | null;
    headquarter: string | null;
    foundedYear: number | null;
    revenue: string | null;
    overview: string | null;
    specialties: string[];
    locations?: string[];
    fundingStatus?: string | null;
    fundingRounds?: number | null;
    latestFundingDate?: string | null;
  } | null;
}

export interface MapToPositionResult {
  added: number;
  alreadyIn: number;
  /** Left out by the workspace's suppression list. */
  suppressed: number;
  /** Left out: their processing is restricted. */
  restricted: number;
}

/** What a person's document is; the server's `PersonDocumentCategory` tokens. */
export type PersonDocumentCategory =
  | "cv"
  | "cover_letter"
  | "reference"
  | "certificate"
  | "assessment"
  | "confidential_report"
  | "other"
  | "consent_evidence";

/** One file of a person's document. */
export interface PersonDocumentVersion {
  id: string;
  versionNo: number;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  uploadedBy: string;
  uploadedByName: string | null;
  uploadedAt: string;
  /** A PDF or an image, which the drawer previews; anything else is downloaded. */
  previewable: boolean;
  /** A Word, ODT or RTF file, which also downloads as a PDF. */
  pdfConvertible: boolean;
  /** Whoever uploaded it, or a workspace admin. */
  removable: boolean;
}

/** A CV, cover letter or reference on a person, with its files newest first. Staff-only. */
export interface PersonDocument {
  id: string;
  category: PersonDocumentCategory;
  title: string;
  primaryCv: boolean;
  projectId: string | null;
  projectTitle: string | null;
  createdBy: string;
  createdByName: string | null;
  createdAt: string;
  updatedAt: string;
  /** Whoever filed it, or a workspace admin. */
  removable: boolean;
  versions: PersonDocumentVersion[];
}

export interface PersonDocumentUpload {
  outcome: "created" | "new_version";
  document: PersonDocument;
}

export interface UpdatePersonDocumentPayload {
  title?: string;
  category?: PersonDocumentCategory;
  primaryCv?: boolean;
}

/** What erasing a person deletes, counted by the server for the confirmation (`GET /candidates/{id}/erase-preview`). */
export interface PersonErasurePreview {
  personId: string;
  fullName: string;
  positions: number;
  notes: number;
  documents: number;
  files: number;
  emails: number;
  outreachRuns: number;
  meetings: number;
  recordings: number;
  tasks: number;
  /** The error code the erasure would answer right now (`PERSON_ERASE_SEND_IN_FLIGHT`), or null. */
  blockedBy: string | null;
  /** ISO day they last asked for deletion from their privacy page, if lately; prefills Received on. */
  requestedOn: string | null;
}

/** The request an export or an erasure answers, as the admin logs it; both optional, both on the audit line. */
export interface DataRequestDetails {
  requestReference: string | null;
  /** ISO yyyy-MM-dd. */
  requestReceivedOn: string | null;
}

/** The letter confirming an erasure to the person (`POST /candidates/{id}/erase`): never stored, so this is its only copy. */
export interface PersonErasureConfirmation {
  fileName: string;
  html: string;
  text: string;
}

/** For the export dialog (`GET /candidates/{id}/subject-access-preview`). */
export interface SubjectAccessPreview {
  /** ISO day they last asked for a copy from their privacy page, if lately; prefills Received on. */
  requestedOn: string | null;
}

/** What the Add form's LinkedIn lookup answered. Only `found` carries a profile, only `held` an executive. */
export type ProfileLookupOutcome = "found" | "notFound" | "held" | "unavailable";

/** Research read off a profile, in the Add form's fields; nothing is stored until the form is saved. */
export interface LookedUpProfile {
  linkedinUrl: string;
  fullName: string | null;
  title: string | null;
  summary: string | null;
  employerName: string | null;
  employerLinkedinUrl: string | null;
  employerLogoUrl: string | null;
  /** The company row this position already holds for the employer; null when the save files it into the universe. */
  employerTriageCompanyId: string | null;
  locationCity: string | null;
  locationCountry: string | null;
  career: CandidateCareerEntry[];
  languages: string[];
  /** A `data:` URL — the photo is not stored until the save. */
  photoDataUrl: string | null;
}

/** The executive this position already maps at a profile. */
export interface HeldCandidate {
  candidate: Candidate;
  addedBy: AddedBy | null;
  companyLogoUrl: string | null;
}

export interface ProfileLookupResult {
  outcome: ProfileLookupOutcome;
  profile: LookedUpProfile | null;
  held: HeldCandidate | null;
}
