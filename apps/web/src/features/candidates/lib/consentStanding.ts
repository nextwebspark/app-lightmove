import type { RowSelectionState } from "@tanstack/react-table";
import type { ConsentStanding, ConsentStandingTone, PoolRow } from "../api/types";
import { candidatesWording } from "../wording";

/**
 * A person's consent colour (#1475, `Candidates.dc.html`'s standing pill and `SettingsDataRetention.dc.html`'s clocks):
 * red an objection, dark green kept on file, light green for a position, orange asked, grey nothing in force.
 */
export const STANDING_LABELS: Record<ConsentStandingTone, string> = {
  do_not_contact: "Do not contact",
  keep_on_file: "Consent to keep on file",
  for_a_position: "Consent for a position",
  asked: "Consent asked",
  no_consent: "No consent",
};

export const STANDING_CLASSES: Record<ConsentStandingTone, string> = {
  do_not_contact: "bg-u-offlimits-tint text-u-offlimits",
  keep_on_file: "bg-u-direct text-u-surface",
  for_a_position: "bg-u-direct-tint text-u-direct",
  asked: "bg-u-signal-tint text-u-signal",
  no_consent: "bg-u-surface text-u-text3",
};

/**
 * Whether the no-consent warning applies (#1476): no consent in force, or asked and not answered. Do not contact
 * outranks a consent in the colour, so it says nothing about one; it is never warned of here, being shown on its own.
 */
export function warnsOfNoConsent(tone: ConsentStandingTone | null | undefined): boolean {
  return tone === "no_consent" || tone === "asked";
}

/** How long each standing holds someone, in the order the retention card lists them (E1). */
export const STANDING_CLOCKS: readonly { tone: ConsentStandingTone; line: string }[] = [
  { tone: "no_consent", line: "6 months after their last activity" },
  { tone: "for_a_position", line: "While the position is open, then 12 months after it closes" },
  { tone: "keep_on_file", line: "Until the consent ends" },
  { tone: "asked", line: "3 months from the request, answered or not" },
  { tone: "do_not_contact", line: "Never contacted again; their suppression entry stays until an admin removes it" },
];

/** The line beside the pill: when the retention review lists them, or why it does not yet. */
export function standingLineOf(standing: ConsentStanding, day: (instant: string) => string): string {
  if (standing.tone === "do_not_contact") {
    return candidatesWording.text("consentStanding.theyObjectedNeverContactedAgain");
  }
  if (standing.heldWhileOpen || !standing.reviewFrom) {
    return candidatesWording.text("consentStanding.notListedForReviewWhile");
  }
  return standing.tone === "no_consent"
    ? candidatesWording.text("consentStanding.listedForReviewFromUnless", { reviewFrom: day(standing.reviewFrom) })
    : candidatesWording.text("consentStanding.listedForReviewFrom", { reviewFrom: day(standing.reviewFrom) });
}

/** How many of the selected rows the no-consent warning applies to (#1476). */
export function withoutConsentOf(rows: readonly PoolRow[], selection: RowSelectionState): number {
  return rows.filter((row) => selection[row.personId] && warnsOfNoConsent(row.consentTone)).length;
}
