import type { PersonTimelineEntry } from "../api/types";
import { TRIAGE_STAGES } from "../../triage/lib/triageStages";
import { statusLabelOf } from "./pipelineStatus";
import { dayKeyOf, formatDate, formatInstantTime, formatShortDate, formatWeekdayDateTime } from "../../../lib/datetime";
import { noteOutcomeOf, outcomeLabel } from "./noteOutcomes";
import { candidatesWording } from "../wording";

/**
 * A person's history as sentences: what the actor did, and a second line of detail. Worded as the
 * Position and Candidates mockups word it, and from the viewer's side — a line about the position the
 * drawer was opened from says "this position", any other names it.
 */
export interface TimelineLine {
  key: number;
  actorName: string;
  text: string;
  detail: string | null;
  /** The note this line names was edited since; its excerpt is the edited text. */
  isEdited: boolean;
  occurredAt: string;
}

/** The door a line's `door` detail names, as the server writes it (an enum name). */
export const DOORS: Record<string, string> = {
  MANUAL: "Added by hand",
  CSV: "Imported from a spreadsheet",
  EXTENSION: "Captured with the plugin",
  AI_SOURCED: "Found by Find executives",
  PEOPLE_SEARCH: "Filed from a people search",
};

const VENDORS: Record<string, string> = {
  BRIGHTDATA: "Bright Data",
  CONTACTOUT: "ContactOut",
  HARVESTAPI: "HarvestAPI",
};

/** Why a sequence ended short, as its `reason` detail names it; a consultant's own Stop needs no reason. */
export const STOP_REASONS: Record<string, string> = {
  DO_NOT_CONTACT: "Marked do not contact",
  PROCESSING_RESTRICTED: "Processing was restricted",
  LEFT_THE_RUNNING: "No longer in the running",
  UNMAPPED: "Removed from the position",
  ADDRESS_REMOVED: "The address was removed",
  MAILBOX_INACTIVE: "The sender's mailbox was disconnected",
  MAILBOX_MOVED: "The sender reconnected their mailbox",
  BOOKING_LINK_UNAVAILABLE: "The sender's booking link had no page behind it",
  SEND_FAILED: "The mail service refused the email",
  SEND_UNCERTAIN: "A send may not have gone through, so nothing more was sent",
  POSITION_ARCHIVED: "The position was archived",
  OPTED_OUT: "They opted out of emails",
  BOUNCED: "The address bounced",
  BOOKED: "A call was booked",
};

/** A `LAWFUL_BASIS_CHANGED` line's basis, as the server writes it (an enum name). */
const BASES: Record<string, string> = {
  LEGITIMATE_INTEREST: "Legitimate interest",
  CONSENT: "Consent",
  CONTRACT: "Contract",
};

/** The fields an `UPDATED_FROM_CALL` line names, by the key the server writes; never their values. */
const CALL_FIELDS: Record<string, string> = {
  noticePeriod: "Notice period",
  baseSalary: "Base salary",
  bonus: "Bonus",
  allowances: "Allowances",
  location: "Location",
  motivation: "Motivation",
  expectedPackage: "Expected package",
  openToRelocate: "Open to relocate",
  task: "a task",
};

/** "Notice period and Base salary"; "Notice period, Bonus and Allowances". */
function callFieldsOf(keys: string | undefined): string {
  const labels = (keys ?? "")
    .split(",")
    .filter(Boolean)
    .map((key) => CALL_FIELDS[key] ?? key);
  if (labels.length <= 1) return labels[0] ?? "the record";
  return `${labels.slice(0, -1).join(", ")} and ${labels[labels.length - 1]}`;
}

export const NOTE_VERBS: Record<string, string> = {
  GENERAL: "wrote a note",
  CALL: "logged a call",
  MEETING: "logged a meeting",
  EMAIL: "logged an email",
  LINKEDIN: "logged a LinkedIn message",
  WHATSAPP: "logged a WhatsApp message",
};

export function timelineLines(
  entries: readonly PersonTimelineEntry[],
  currentProjectId: string | null,
  { withPerson = false }: { withPerson?: boolean } = {},
): TimelineLine[] {
  return entries.map((entry) => {
    const person = withPerson ? (entry.personName ?? "someone") : null;
    const { text, detail } = phraseOf(entry, currentProjectId, person);
    return {
      key: entry.id,
      actorName: actorNameOf(entry),
      text,
      detail,
      isEdited: detail !== null && entry.noteEditedAt != null,
      occurredAt: entry.occurredAt,
    };
  });
}

/**
 * {@code person} is the subject's name in the workspace feed, where a line has to say whom it is
 * about; in a person's own drawer it is null and the line leaves them out.
 */
function phraseOf(
  entry: PersonTimelineEntry,
  currentProjectId: string | null,
  person: string | null,
): { text: string; detail: string | null } {
  const here = entry.projectId !== null && entry.projectId === currentProjectId;
  const where = here ? "this position" : (entry.projectTitle ?? "a position");
  const { details } = entry;
  const door = details.door ? (DOORS[details.door] ?? null) : null;
  const them = person ? ` ${person}` : "";
  const onThem = person ? ` on ${person}` : "";
  const forThem = person ? ` for ${person}` : "";

  switch (entry.kind) {
    case "ADDED_TO_POOL":
      return {
        text: here ? `added${them} to this position` : `added${them} to the candidates from ${where}`,
        detail: door,
      };
    case "MAPPED":
      return {
        text: `added${them} to ${where}`,
        detail: [door, candidatesWording.text("candidateActivity.alreadyInYourCandidatesSo")]
          .filter(Boolean)
          .join(" · "),
      };
    case "UNMAPPED":
      return { text: `removed${them} from ${where}`, detail: null };
    case "STATUS_CHANGED":
      return {
        text: `marked${them} ${statusLabel(details.to, details.toLabel)} on ${where}`,
        detail:
          [
            details.from
              ? `${statusLabel(details.from, details.fromLabel)} → ${statusLabel(details.to, details.toLabel)}`
              : null,
            details.reason ? `Why: ${details.reason}` : null,
          ]
            .filter(Boolean)
            .join(" · ") || null,
      };
    case "EXIT_REASON_CHANGED":
      return {
        text: `changed why${them || " they"} left ${where}`,
        detail: details.fromReason ? `${details.fromReason} → ${details.reason}` : `Why: ${details.reason}`,
      };
    case "TRIAGE_STATUS_CHANGED": {
      const to = triageStageLabel(details.to);
      return {
        text: `moved${them || " them"} to ${to} on ${where}`,
        detail: [
          details.from ? `${triageStageLabel(details.from)} → ${to}` : null,
          String(details.withCompany) === "true" ? "With their company" : null,
        ]
          .filter(Boolean)
          .join(" · ") || null,
      };
    }
    case "NEXT_ACTION_SET": {
      if (String(details.cleared) === "true") {
        return { text: `cleared the next action${forThem} on ${where}`, detail: null };
      }
      const due = details.dueAt ? callTimeOf(details.dueAt) : null;
      return {
        text: `set the next action${forThem} on ${where}`,
        detail: [details.text, due ? `due ${due}` : null].filter(Boolean).join(" · ") || null,
      };
    }
    case "CLIENT_VISIBILITY_CHANGED":
      return {
        text:
          String(details.visible) === "true"
            ? `made${them || " them"} visible to the client on ${where}`
            : `hid${them || " them"} from the client on ${where}`,
        detail: null,
      };
    case "PROFILE_EDITED":
      return {
        text: person ? `edited${them}` : "edited the profile",
        detail: details.backgroundConfirmed === "true" ? "Background confirmed" : null,
      };
    case "UPDATED_FROM_CALL": {
      const fields = callFieldsOf(details.fields);
      const day = details.callAt ? callTimeOf(details.callAt) : null;
      return {
        text:
          String(details.reverted) === "true"
            ? `undid ${fields}${forThem} from the call transcript`
            : `${details.fields === "task" ? "added" : "updated"} ${fields}${forThem} from the call transcript`,
        detail: [details.call, day].filter(Boolean).join(" · ") || null,
      };
    }
    case "CONTACTS_EDITED":
      return { text: person ? `edited the contacts of ${person}` : "edited the contacts", detail: null };
    case "CONTACT_FOUND": {
      const what = details.channel === "PHONE" ? "a phone number" : "an email";
      const found = Number(details.found ?? "0");
      return found > 0
        ? { text: `found ${what}${forThem} through ${vendorOf(details.via) ?? "ContactOut"}`, detail: null }
        : { text: `looked for ${what}${forThem}`, detail: "None found" };
    }
    case "RESEARCHED":
      return {
        text: person ? `researched ${person}` : "researched the profile",
        detail: vendorOf(details.vendor) ? `Through ${vendorOf(details.vendor)}` : null,
      };
    case "AI_ASSESSED":
      // A line written before the scope was recorded is the old deep enrich, which did both.
      if (details.scope === "BACKGROUND") return { text: `had the AI suggest the background${forThem}`, detail: null };
      return {
        text: `had the AI assess${them || " them"}${details.scope ? ` on ${where}` : ""}`,
        detail: here ? candidatesWording.text("candidateActivity.scoredAgainstThisBrief") : null,
      };
    case "ASSESSMENT_REVIEWED":
      return { text: `reviewed the assessment${forThem} on ${where}`, detail: null };
    case "NOTE_ADDED":
      return {
        text: `${NOTE_VERBS[details.kind ?? "GENERAL"] ?? NOTE_VERBS.GENERAL}${onThem}${aboutOf(entry, here)}`,
        detail: noteDetailOf(entry.noteExcerpt, details.outcome),
      };
    case "NOTE_EDITED":
      return { text: `edited a note${onThem}${aboutOf(entry, here)}`, detail: entry.noteExcerpt };
    case "NOTE_REMOVED":
      return { text: `deleted a note${onThem}${aboutOf(entry, here)}`, detail: null };
    case "NOTE_RESTORED":
      return { text: `restored a note${onThem}${aboutOf(entry, here)}`, detail: noteDetailOf(entry.noteExcerpt, details.outcome) };
    case "TAGGED":
      return { text: `tagged${them} ${details.tag ?? "with a tag"}`, detail: null };
    case "UNTAGGED":
      return {
        text: person ? `removed ${details.tag ?? "a tag"} from ${person}` : `removed the tag ${details.tag ?? ""}`.trim(),
        detail: null,
      };
    case "OWNER_CHANGED":
      return details.ownerUserId
        ? { text: `made ${details.owner ?? "someone"} the owner${person ? ` of ${person}` : ""}`, detail: null }
        : { text: `cleared the owner${person ? ` of ${person}` : ""}`, detail: null };
    case "DO_NOT_CONTACT_SET":
      return { text: `marked${them} do not contact`, detail: null };
    case "DO_NOT_CONTACT_CLEARED":
      return { text: `cleared do not contact${onThem}`, detail: null };
    case "PROCESSING_RESTRICTED":
      return { text: `restricted processing${onThem}`, detail: null };
    case "PROCESSING_RESTRICTION_LIFTED":
      return { text: `lifted the processing restriction${onThem}`, detail: null };
    case "LAWFUL_BASIS_CHANGED":
      return {
        text: details.basis ? `recorded a lawful basis${forThem}` : `put the lawful basis${forThem} back on the default`,
        detail: details.basis ? BASES[details.basis] ?? null : null,
      };
    case "PRIVACY_NOTICE_SENT":
      return {
        text: `told${them || " them"} the firm holds their details`,
        detail: details.channel === "OUTREACH_EMAIL"
          ? candidatesWording.text("candidateActivity.inTheFirstOutreachEmail")
          : candidatesWording.text("candidateActivity.privacyNotice"),
      };
    case "PRIVACY_NOTICE_MARKED":
      return { text: `marked${them} as notified`, detail: details.notifiedOn ? `Told on ${details.notifiedOn}` : null };
    case "PRIVACY_NOTICE_FAILED":
      return {
        text: `sent${them || " them"} a privacy notice that could not be delivered`,
        detail: candidatesWording.text("candidateActivity.notMarkedAsNotified"),
      };
    case "PRIVACY_OBJECTED":
      return {
        text: "objected from their privacy page",
        detail: candidatesWording.text("candidateActivity.doNotContactSetAnd"),
      };
    case "PRIVACY_OPTED_OUT":
      return {
        text: "stopped emails from an outreach email",
        detail: candidatesWording.text("candidateActivity.everySequenceStoppedDoNot"),
      };
    case "OBJECTION_RECORDED":
      return {
        text: "recorded an objection: do not contact",
        detail: candidatesWording.text("candidateActivity.everySequenceStoppedAndAdded"),
      };
    case "CONSENT_REQUESTED":
      return {
        text:
          String(details.renewal) === "true"
            ? `asked${them || " them"} again to keep their details on file`
            : `asked${them || " them"} for consent`,
        detail: (details.purposes ?? "")
          .split(",")
          .filter(Boolean)
          .map((purpose) => consentPurposePhrase(purpose))
          .join(" · ") || null,
      };
    case "CONSENT_REQUEST_FAILED":
      return {
        text: `sent${them || " them"} a consent request that could not be delivered`,
        detail: candidatesWording.text("candidateActivity.nothingTheyWereAskedAbout"),
      };
    case "CONSENT_ANSWERED":
      return {
        text: consentAnswerPhrase(details.status, details.purpose, details.via === "by_hand"),
        detail: details.via === "by_hand"
          ? candidatesWording.text("candidateActivity.recordedByHand")
          : candidatesWording.text("candidateActivity.onTheirPrivacyPage"),
      };
    case "CONSENT_EXPIRED":
      return { text: candidatesWording.text("candidateActivity.noAnswerOrTheConsent", {
        consentPurposePhrase: consentPurposePhrase(details.purpose),
      }), detail: "Nothing else changed" };
    case "PRIVACY_REQUEST_RECEIVED":
      return {
        text: details.kind === "deletion" ? "asked for their data to be deleted" : "asked for a copy of their data",
        detail: candidatesWording.text("candidateActivity.fromTheirPrivacyPage"),
      };
    case "OUTREACH_ENROLLED":
      return {
        text: `added${them} to ${details.sequence ? `the sequence ${details.sequence}` : "a sequence"} on ${where}`,
        detail: null,
      };
    case "EMAIL_SENT":
      return {
        text: `emailed${them} on ${where}`,
        detail: [details.sequence, details.step ? `step ${details.step}` : null].filter(Boolean).join(", ") || null,
      };
    case "EMAIL_REPLIED":
      return { text: details.sequence ? `replied to the sequence ${details.sequence} on ${where}` : `replied on ${where}`, detail: null };
    case "OUTREACH_STOPPED":
      return {
        text: `stopped ${details.sequence ? `the sequence ${details.sequence}` : "a sequence"}${forThem} on ${where}`,
        detail: details.reason ? (STOP_REASONS[details.reason] ?? null) : null,
      };
    case "MEETING_BOOKED":
      return {
        text: isBookedThroughLink(entry)
          ? `booked a call through the booking link on ${where}`
          : `booked a call${forThem} on ${where}`,
        detail: details.startsAt ? callTimeOf(details.startsAt) : null,
      };
    case "MEETING_RESCHEDULED":
      return {
        text: `moved a call${forThem} on ${where}`,
        detail: details.startsAt
          ? [details.previousStartsAt ? callTimeOf(details.previousStartsAt) : null, callTimeOf(details.startsAt)]
              .filter(Boolean)
              .join(" → ")
          : null,
      };
    case "MEETING_CANCELLED":
      return {
        text: `cancelled a call${forThem} on ${where}`,
        detail: details.startsAt ? callTimeOf(details.startsAt) : null,
      };
    case "DOCUMENT_ADDED":
      return { text: `uploaded ${documentOf(details.category, "a")}${onThem}`, detail: details.document ?? null };
    case "DOCUMENT_VERSION_ADDED":
      return {
        text: `uploaded version ${details.version ?? "?"} of ${documentOf(details.category, "the")}${onThem}`,
        detail: details.document ?? null,
      };
    case "DOCUMENT_VERSION_REMOVED":
      return {
        text: `deleted version ${details.version ?? "?"} of ${documentOf(details.category, "the")}${onThem}`,
        detail: details.document ?? null,
      };
    case "DOCUMENT_REMOVED":
      return { text: `deleted ${documentOf(details.category, "a")}${onThem}`, detail: null };
  }
  // A kind a newer server writes still has to draw: a line with no phrase once blanked the whole page.
  return { text: `updated${them || " the record"}`, detail: null };
}

function isBookedThroughLink(entry: PersonTimelineEntry): boolean {
  return entry.kind === "MEETING_BOOKED" && String(entry.details.viaLink) === "true";
}

/** "Thu 2 Oct, 14:00", in the person's zone. */
function callTimeOf(isoInstant: string): string | null {
  return formatWeekdayDateTime(isoInstant);
}

/** A reply, or a call booked through the link, is the executive's own act; a stop nobody pressed is Uncava's. */
function actorNameOf(entry: PersonTimelineEntry): string {
  if (entry.kind === "EMAIL_REPLIED" || isBookedThroughLink(entry)) return entry.personName ?? "They";
  if (entry.kind === "OUTREACH_STOPPED" && entry.actorName === null) return "Uncava";
  return entry.actorName ?? "Someone";
}

export const DOCUMENT_NOUNS: Record<string, string> = {
  CV: "CV",
  COVER_LETTER: "cover letter",
  REFERENCE: "reference",
  CERTIFICATE: "certificate",
  ASSESSMENT: "assessment",
  OTHER: "document",
};

/** The line names the category; the document's own title is the detail, and only while it exists. */
function documentOf(category: string | undefined, article: "a" | "the"): string {
  const noun = DOCUMENT_NOUNS[category ?? "OTHER"] ?? "document";
  return `${article === "a" && /^[aeiou]/.test(noun) ? "an" : article} ${noun}`;
}

/**
 * A person's latest line as the Candidates grid's Last activity cell reads it: what was done, without
 * the actor, sentence-cased; and who did it, when — "Today 10:12" or "22 Sep".
 */
export function lastActivityOf(entry: PersonTimelineEntry, now: Date = new Date()): { text: string; meta: string } {
  const { text } = phraseOf(entry, null, null);
  return {
    text: text.charAt(0).toUpperCase() + text.slice(1),
    meta: `${entry.actorName ?? "Someone"} · ${shortWhen(entry.occurredAt, now)}`,
  };
}

export function shortWhen(isoInstant: string, now: Date = new Date()): string {
  const at = new Date(isoInstant);
  if (Number.isNaN(at.getTime())) return "—";
  const day = dayKeyOf(at);
  const today = dayKeyOf(now);
  if (day === today) return `Today ${formatInstantTime(at)}`;
  return day.slice(0, 4) === today.slice(0, 4) ? (formatShortDate(at) ?? "—") : formatDate(at);
}

function aboutOf(entry: PersonTimelineEntry, here: boolean): string {
  if (entry.projectId === null && entry.projectTitle === null) return "";
  return here ? " about this position" : ` about ${entry.projectTitle ?? "a position"}`;
}

/** The label the line was written with; an older line carries only one of the seven built-in keys. */
export function statusLabel(value: string | undefined, snapshot: string | undefined): string {
  if (snapshot) return snapshot;
  return value ? statusLabelOf(value) : "—";
}

function vendorOf(value: string | undefined): string | null {
  return value ? (VENDORS[value] ?? null) : null;
}

/** A Companies stage as the sub-nav names it; an unknown token as written. */
export function triageStageLabel(status: string | undefined): string {
  return TRIAGE_STAGES.find((stage) => stage.status === status)?.label ?? status ?? "another stage";
}

const CONSENT_PURPOSES: Record<string, string> = {
  keep_on_file: "keeping their details on file",
  share_with_client: "sharing their profile with a client",
  marketing: "career and market updates",
};

/** A consent purpose token as a timeline line names it. */
export function consentPurposePhrase(purpose: string | undefined): string {
  const phrase = CONSENT_PURPOSES[purpose ?? ""] ?? "consent";
  return phrase.charAt(0).toUpperCase() + phrase.slice(1);
}

/** "agreed to keeping their details on file", or "recorded that they declined …" when a colleague recorded it. */
export function consentAnswerPhrase(status: string | undefined, purpose: string | undefined, byHand: boolean): string {
  const what = CONSENT_PURPOSES[purpose ?? ""] ?? "a consent request";
  const verb = status === "given" ? "agreed to" : status === "withdrawn" ? "withdrew consent to" : "declined";
  return byHand ? `recorded that they ${verb} ${what}` : `${verb} ${what} on their privacy page`;
}

/** A logged call's or message's outcome before its words: "No answer · Rang twice". */
function noteDetailOf(excerpt: string | null | undefined, outcome: string | null | undefined): string | null {
  const said = noteOutcomeOf(outcome);
  return [said ? outcomeLabel(said) : null, excerpt?.trim() || null].filter(Boolean).join(" · ") || null;
}
