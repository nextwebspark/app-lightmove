import { formatInstantDate, formatInstantTime, formatMonthYear, formatShortDate } from "../../../lib/datetime";
import type {
  ConsentChannel,
  ConsentChoice,
  ConsentChoiceStanding,
  ConsentStandingTone,
  PersonConsent,
  PersonNote,
  PersonPosition,
  PersonPrivacy,
  PersonRecord,
  PersonTimelineEntry,
  PoolConsentFilter,
} from "../api/types";

/**
 * The words and marks of a consent answer (V280), as `Candidates.dc.html` and `CandidatesConsentDialogs.dc.html` draw
 * them: a yes for all roles, a yes for named roles, nothing yet, or a no.
 */
export type ConsentMarkKind = "all" | "role" | "none" | "declined";

export const CONSENT_LABELS: Record<ConsentMarkKind, string> = {
  all: "Yes · all roles",
  role: "Yes · this role only",
  none: "No consent yet",
  declined: "Declined",
};

/** A position card's word beside its mark. */
export const CONSENT_SHORT_LABELS: Record<ConsentMarkKind, string> = {
  all: "All roles",
  role: "This role",
  none: "No consent",
  declined: "Declined",
};

/** The tag on a note that proves an answer, whatever kind of note it was logged as. */
export const CONSENT_PROOF_TAGS: Record<
  NonNullable<PersonNote["consentProof"]>,
  { kind: ConsentMarkKind; label: string }
> = {
  all_roles: { kind: "all", label: "Consent · all roles" },
  this_role: { kind: "role", label: "Consent · this role only" },
  declined: { kind: "declined", label: "Declined" },
};

/** The days an email request waits for an answer before it lapses. */
export const ASK_DAYS = 30;

export function markKindOf(standing: ConsentChoiceStanding | null | undefined): ConsentMarkKind {
  if (standing === "all_roles") return "all";
  if (standing === "this_role") return "role";
  if (standing === "declined") return "declined";
  return "none";
}

export function markKindOfTone(tone: ConsentStandingTone): ConsentMarkKind {
  if (tone === "keep_on_file") return "all";
  if (tone === "for_a_position") return "role";
  if (tone === "do_not_contact") return "declined";
  return "none";
}

/** The deciding answer: when, until when, how it came and what proves it. */
interface ConsentAnswerFacts {
  at: string | null;
  endsAt: string | null;
  channel: ConsentChannel | null;
  onTheirPage: boolean;
  noteId: string | null;
  files: number;
}

/** Where a person stands, across every position or on the one asked about. */
export interface ConsentState {
  kind: ConsentMarkKind;
  /** The positions a yes to named roles stands on. */
  roleIds: readonly string[];
  answer: ConsentAnswerFacts | null;
  /** An email request still waiting. */
  asked: { at: string; until: string | null } | null;
  /** A yes for all roles that ran out with no answer to the reminder. */
  endedAt: string | null;
  /** The reminder a yes for all roles is waiting on. */
  renewalAskedAt: string | null;
}

export const NO_CONSENT: ConsentState = {
  kind: "none",
  roleIds: [],
  answer: null,
  asked: null,
  endedAt: null,
  renewalAskedAt: null,
};

/** A person's state from their record; `projectId` narrows it to one position, where only that role's yes counts. */
export function consentStateOf(
  privacy: PersonPrivacy | null | undefined,
  projectId: string | null = null,
  now: number = Date.now(),
): ConsentState {
  const standing = privacy?.standing;
  if (!privacy || !standing) return NO_CONSENT;
  const roleIds = standing.thisRolePositionIds;
  const overall = markKindOf(standing.choice);
  const kind = overall === "role" && projectId && !roleIds.includes(projectId) ? "none" : overall;
  const consents = privacy.consents;
  const deciding = decidingRowOf(kind, consents, projectId ?? roleIds[0] ?? null);
  const open = latest(
    consents.filter(
      (consent) =>
        consent.status === "requested" &&
        consent.requestedAt !== null &&
        consent.purpose !== "marketing" &&
        // An ask about another position never reads as asked on this one.
        (!projectId || !consent.projectId || consent.projectId === projectId) &&
        (!consent.requestOpenUntil || Date.parse(consent.requestOpenUntil) > now),
    ),
    (consent) => consent.requestedAt,
  );
  const keptOnFile = consents.find((consent) => consent.purpose === "keep_on_file" && !consent.projectId);
  const renewing =
    kind === "all" && keptOnFile?.status === "given" && keptOnFile.requestOpenUntil && keptOnFile.requestedAt
      ? keptOnFile.requestedAt
      : null;
  const ended =
    kind === "none" && !open && keptOnFile?.status === "expired"
      ? (keptOnFile.validUntil ?? keptOnFile.answeredAt)
      : null;
  return {
    kind,
    roleIds,
    answer: deciding ? factsOf(deciding) : null,
    asked: kind === "none" && open?.requestedAt ? { at: open.requestedAt, until: open.requestOpenUntil } : null,
    endedAt: ended,
    renewalAskedAt: renewing,
  };
}

function decidingRowOf(
  kind: ConsentMarkKind,
  consents: readonly PersonConsent[],
  projectId: string | null,
): PersonConsent | null {
  if (kind === "all") {
    return (
      consents.find(
        (consent) => consent.purpose === "keep_on_file" && !consent.projectId && consent.status === "given",
      ) ?? null
    );
  }
  if (kind === "role") {
    return (
      consents.find(
        (consent) => consent.purpose === "mandate" && consent.projectId === projectId && consent.status === "given",
      ) ?? null
    );
  }
  if (kind === "declined") {
    return latest(
      consents.filter((consent) => consent.status === "declined" || consent.status === "withdrawn"),
      (consent) => consent.answeredAt,
    );
  }
  return null;
}

function factsOf(consent: PersonConsent): ConsentAnswerFacts {
  return {
    at: consent.answeredAt,
    endsAt: consent.validUntil,
    channel: consent.channel,
    // A stop link or one-click Unsubscribe is their own act too, but from their inbox: it reads "By email".
    onTheirPage: consent.answeredVia === "page" && consent.channel !== "email",
    noteId: consent.evidenceNoteId,
    files: consent.evidenceDocumentIds.length,
  };
}

function latest<T>(rows: readonly T[], at: (row: T) => string | null): T | null {
  return rows.reduce<T | null>((best, row) => {
    const when = at(row);
    if (!when) return best;
    const bestAt = best ? at(best) : null;
    return !bestAt || Date.parse(when) > Date.parse(bestAt) ? row : best;
  }, null);
}

const HOW: Record<ConsentChannel, string> = {
  phone: "On a call",
  meeting: "In a meeting",
  email: "By email",
  message: "In a message",
  in_writing: "In a note",
  privacy_page: "On the consent page",
};

function day(instant: string | null | undefined): string {
  return formatInstantDate(instant) ?? "";
}

function shortDay(instant: string | null | undefined): string {
  return formatShortDate(instant) ?? "";
}

/**
 * The person's chip: all roles, how many named roles (their titles are the tooltip's, so a long one never pushes the
 * header's Do not contact onto a second line), else No consent, asked, ended or Declined.
 */
export function consentChipLabelOf(state: ConsentState): string {
  if (state.kind === "all") return "Consent · all roles";
  if (state.kind === "declined") return "Declined";
  if (state.kind === "role") {
    return state.roleIds.length === 1 ? "Consent · 1 role" : `Consent · ${state.roleIds.length} roles`;
  }
  if (state.asked) return `No consent · asked ${shortDay(state.asked.at)}`;
  if (state.endedAt) return `Ended ${shortDay(state.endedAt)}`;
  return "No consent";
}

/** A grid row knows only its colour: the chip says what that colour means, never a role or a day it cannot see. */
export function poolChipLabelOf(tone: ConsentStandingTone): string {
  switch (tone) {
    case "keep_on_file":
      return "Consent · all roles";
    case "for_a_position":
      return "Consent · named roles";
    case "asked":
      return "No consent · asked";
    case "do_not_contact":
      return "Declined";
    case "no_consent":
      return "No consent";
  }
}

/** How long it lasts, in a few words: "Ends Sep 2028", "While the search is open, and 12 months after". */
export function consentTermsOf(state: ConsentState): string {
  switch (state.kind) {
    case "all": {
      const ends = state.answer?.endsAt;
      if (!ends) return "";
      return state.renewalAskedAt
        ? `Ends ${day(ends)} · reminder sent ${shortDay(state.renewalAskedAt)}`
        : `Ends ${formatMonthYear(ends) ?? ""}`;
    }
    case "role":
      if (state.roleIds.length > 1) return "While each search is open, and 12 months after";
      return state.answer?.endsAt
        ? `Ends ${day(state.answer.endsAt)}`
        : "While the search is open, and 12 months after";
    case "declined":
      return "Never ends · hidden from every client";
    case "none":
      if (state.asked) {
        return state.asked.until
          ? `Asked by email ${shortDay(state.asked.at)} · lapses ${shortDay(state.asked.until)} if unanswered`
          : `Asked by email ${shortDay(state.asked.at)}`;
      }
      return state.endedAt ? `Their yes for all roles ended ${day(state.endedAt)}, with no answer to the reminder` : "";
  }
}

/** One line: how and when it came, and what proves it. */
export function consentProofLineOf(state: ConsentState): string {
  const answer = state.answer;
  if (!answer) return state.asked ? `Asked by email · ${shortDay(state.asked.at)}` : "Not asked yet";
  if (answer.onTheirPage) return `Answered on the consent page · ${day(answer.at)}`;
  const when = answer.at ? `${shortDay(answer.at)}, ${formatInstantTime(answer.at) ?? ""}` : "";
  const proof = [
    answer.noteId ? "note" : null,
    answer.files > 0 ? `${answer.files} ${answer.files === 1 ? "file" : "files"}` : null,
  ].filter(Boolean);
  return [[answer.channel ? HOW[answer.channel] : "Recorded", when].filter(Boolean).join(" · "), proof.join(" and ")]
    .filter(Boolean)
    .join(" · ");
}

/** The roles a yes for named roles covers, by title; one the viewer cannot see is counted, never named. */
export function namedRolesOf(state: ConsentState, titleOf: (projectId: string) => string | null): string {
  const titles = state.roleIds.map(titleOf).filter((title): title is string => !!title);
  const unseen = state.roleIds.length - titles.length;
  if (unseen > 0) titles.push(unseen === 1 ? "1 other role" : `${unseen} other roles`);
  return titles.join(", ");
}

/** The chip's hover line: what it says, which roles, how long it lasts, and its proof. */
export function consentChipTitleOf(
  state: ConsentState,
  label: string,
  titleOf: (projectId: string) => string | null,
): string {
  const proof = state.kind === "none" && !state.asked ? "" : consentProofLineOf(state);
  const head = state.kind === "role" ? `${label} only: ${namedRolesOf(state, titleOf)}` : label;
  return [head, consentTermsOf(state), proof].filter(Boolean).join(" · ");
}

/** The answers the popup offers: about one role inside a position, about some or all of them outside. */
export type ConsentPick = "all" | "role" | "some" | "none" | "declined";

export const PICKS_IN_A_POSITION: readonly ConsentPick[] = ["all", "role", "none", "declined"];
export const PICKS_ON_THE_PERSON: readonly ConsentPick[] = ["all", "some", "none", "declined"];

export function pickLabelOf(pick: ConsentPick): string {
  return pick === "some" ? "Yes · only some roles" : CONSENT_LABELS[pick];
}

export function markOfPick(pick: ConsentPick): ConsentMarkKind {
  return pick === "some" ? "role" : pick;
}

export function isYes(pick: ConsentPick | null): boolean {
  return pick === "all" || pick === "role" || pick === "some";
}

/** The request a pick becomes: a fix inside a position clears that role only, anywhere else every yes. */
export function choiceRequestOf(
  pick: ConsentPick,
  now: ConsentMarkKind,
  projectId: string | null,
  ticked: readonly string[],
): { choice: ConsentChoice; projectIds?: string[] } {
  switch (pick) {
    case "all":
      return { choice: "all_roles" };
    case "role":
      return { choice: "this_role", projectIds: projectId ? [projectId] : [] };
    case "some":
      return { choice: "this_role", projectIds: [...ticked] };
    case "declined":
      return { choice: "declined" };
    case "none":
      if (projectId) return { choice: "none", projectIds: [projectId] };
      return now === "role" ? { choice: "none", projectIds: [...ticked] } : { choice: "none" };
  }
}

/** The end a fresh yes for all roles has: the firm's months from today, never sooner than one already running. */
export function freshYesEndOf(months: number, running: string | null | undefined, today: Date = new Date()): Date {
  const end = new Date(today);
  end.setMonth(end.getMonth() + months);
  const held = running ? new Date(running) : null;
  return held && held.getTime() > end.getTime() ? held : end;
}

const ANSWER_WORDS: Record<string, string> = {
  all_roles: "all roles",
  this_role: "this role only",
  declined: "declined",
  none: "cleared, recorded by mistake",
};

/**
 * A consent line's verb (V280): "recorded consent: all roles", or the person's own answer on their page. A line from
 * before V280 names a purpose and a status instead, and an answer that names neither never reads as a no.
 */
export function consentAnswerPhraseOf(entry: Pick<PersonTimelineEntry, "details" | "projectTitle">): string {
  const { choice, via, status, purpose } = entry.details;
  const onTheirPage = via === "page";
  if (choice) {
    const what =
      choice === "this_role" && entry.projectTitle ? `${entry.projectTitle} only` : (ANSWER_WORDS[choice] ?? choice);
    if (!onTheirPage) return `recorded consent: ${what}`;
    if (choice === "none") return "let their yes for all roles end, on the consent page";
    return `answered on the consent page: ${what}`;
  }
  const subject = PURPOSE_WORDS[purpose ?? ""] ?? "a consent request";
  const verb =
    status === "given"
      ? "agreed to"
      : status === "withdrawn"
        ? "withdrew consent to"
        : status === "declined"
          ? "declined"
          : "answered";
  return onTheirPage ? `${verb} ${subject} on their privacy page` : `recorded that they ${verb} ${subject}`;
}

const PURPOSE_WORDS: Record<string, string> = {
  keep_on_file: "keeping their details on file",
  mandate: "being considered for a position",
  share_with_client: "sharing their profile with a client",
  marketing: "career and market updates",
};

/** The mark a consent line draws, by the answer it records. */
export function answerMarkOf(details: Record<string, string>): ConsentMarkKind {
  if (details.choice === "all_roles") return "all";
  if (details.choice === "this_role") return "role";
  if (details.choice === "declined") return "declined";
  if (details.choice) return "none";
  if (details.status === "given") return details.purpose === "keep_on_file" ? "all" : "role";
  return details.status === "declined" || details.status === "withdrawn" ? "declined" : "none";
}

/** The Candidates grid's Consent filter: may we approach them, and for what. */
export const CONSENT_FILTER_OPTIONS: readonly { value: PoolConsentFilter; label: string }[] = [
  { value: "all_roles", label: "All roles" },
  { value: "named_roles", label: "Named roles only" },
  { value: "none", label: "No consent yet" },
  { value: "asked", label: "Asked, waiting" },
  { value: "declined", label: "Declined" },
];

const CHANNEL_WORDS: Record<string, string> = {
  phone: "call",
  meeting: "meeting",
  email: "email",
  message: "message",
  in_writing: "note",
};

/** One line of the popup's history, newest first: every answer, every ask, and an answer that ended on its own. */
export function consentHistoryLineOf(entry: PersonTimelineEntry): { mark: ConsentMarkKind; line: string } | null {
  const { details } = entry;
  const by = entry.actorName ? ` · ${entry.actorName}` : "";
  const about = entry.projectTitle ? `, ${entry.projectTitle}` : "";
  switch (entry.kind) {
    case "CONSENT_ANSWERED": {
      const mark = answerMarkOf(details);
      if (!details.choice) {
        const phrase = consentAnswerPhraseOf(entry);
        return { mark, line: `${phrase.charAt(0).toUpperCase()}${phrase.slice(1)}` };
      }
      if (details.via === "page") {
        return {
          mark,
          line:
            details.choice === "none"
              ? "Let their yes end, on the consent page"
              : `${CONSENT_LABELS[mark]}${about} · on the consent page`,
        };
      }
      if (details.choice === "none") return { mark, line: `Recorded by mistake, cleared${by}` };
      const how = CHANNEL_WORDS[details.channel ?? ""];
      return {
        mark,
        line: `${CONSENT_LABELS[mark]}${details.choice === "this_role" ? about : ""}${how ? ` · ${how}` : ""}${by}`,
      };
    }
    case "CONSENT_REQUESTED":
      return {
        mark: "none",
        line: `${details.renewal === "true" ? "Reminder email sent" : "Asked by email"}${about}${by}`,
      };
    case "CONSENT_REQUEST_FAILED":
      return { mark: "none", line: "The request email could not be delivered" };
    case "CONSENT_EXPIRED":
      return { mark: "none", line: "Lapsed or ended: no answer" };
    default:
      return null;
  }
}

/** The firm's privacy details an email in its name needs, as the server's `readyForNotices` reads them. */
export const COPY_NEEDS_FIRM_DETAILS =
  "Add your firm's legal name, privacy contact and notice link in Settings → Data & retention to email a copy";

/**
 * Why the consent popup's "Email a copy" cannot go, or null when it can: the server skips the copy in each case, so the
 * box is drawn off with the reason rather than promising an email that never leaves.
 */
export function emailCopyBlockOf(record: PersonRecord, firmReadyForNotices: boolean): string | null {
  if (!firmReadyForNotices) return COPY_NEEDS_FIRM_DETAILS;
  if (record.contacts.emails.length === 0) return "No email on file";
  if (record.doNotContact) return "Do not contact is set";
  if (record.processingRestriction) return "Processing restricted";
  return null;
}

/** A position a yes to only some roles may name: the viewer works on it, so they may record an answer for it. */
export interface ConsentRoleOption {
  projectId: string;
  title: string;
  detail: string | null;
  closed: boolean;
}

export function consentRoleOptionOf(position: PersonPosition): ConsentRoleOption {
  return {
    projectId: position.projectId,
    title: position.positionTitle ?? "Untitled position",
    detail: position.statusLabel ?? null,
    closed: position.positionArchived === true,
  };
}
