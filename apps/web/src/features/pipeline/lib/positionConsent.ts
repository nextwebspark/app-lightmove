import { formatInstantDate, formatMonthYear } from "../../../lib/datetime";
import type { ConsentChannel, PositionConsentRow } from "../../candidates/api/types";
import { CONSENT_LABELS, markKindOf, type ConsentMarkKind } from "../../candidates/lib/consentChoice";

const HOW: Record<ConsentChannel, string> = {
  phone: "On a call",
  meeting: "In a meeting",
  email: "By email",
  message: "In a message",
  in_writing: "In a note",
  privacy_page: "On the consent page",
};

/** A card's consent mark and the lines its tooltip draws (`PositionPipeline.dc.html`). */
export interface CardConsentLines {
  kind: ConsentMarkKind;
  label: string;
  how: string;
  when: string;
  cta: string;
  aria: string;
}

function day(instant: string | null | undefined): string {
  return formatInstantDate(instant) ?? "";
}

function termsOf(row: PositionConsentRow | undefined, kind: ConsentMarkKind, positionTitle: string): string {
  switch (kind) {
    case "all":
      return row?.endsAt ? `Ends ${formatMonthYear(row.endsAt) ?? ""}` : "";
    case "role":
      return `While the ${positionTitle} search is open, and 12 months after`;
    case "declined":
      return "Never ends · hidden from every client";
    case "none":
      return row?.standing === "asked" && row.endsAt ? `Lapses ${day(row.endsAt)} if unanswered` : "";
  }
}

export function cardConsentLinesOf(row: PositionConsentRow | undefined, positionTitle: string): CardConsentLines {
  const kind = markKindOf(row?.standing);
  const label = CONSENT_LABELS[kind];
  const terms = termsOf(row, kind, positionTitle);
  const asked = row?.standing === "asked";
  const how =
    kind === "none" ? (asked ? "Asked by email" : "Not asked yet") : row?.channel ? HOW[row.channel] : "Recorded";
  const lower = terms ? `${terms.charAt(0).toLowerCase()}${terms.slice(1)}` : "";
  const when =
    kind === "none" ? (asked ? terms : "") : [day(row?.answeredAt), lower].filter(Boolean).join(" · ");
  const cta = kind === "none" ? "Click to record their answer" : "Click to change or see the proof";
  return { kind, label, how, when, cta, aria: `Consent: ${label}. ${cta}` };
}

/** Why a Declined keeps them from every client, on the locked switch. */
export function declinedHiddenTitleOf(row: PositionConsentRow | undefined): string {
  const at = day(row?.answeredAt);
  return `They declined${at ? ` on ${at}` : ""}. Declined hides them from every client until an admin undoes it.`;
}
