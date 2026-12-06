import type { RowSelectionState } from "@tanstack/react-table";
import type { ConsentStandingTone, PoolRow } from "../api/types";

/**
 * Whether the no-consent warning applies (#1476): no consent in force, or asked and not answered. Do not contact
 * outranks a consent in the colour, so it says nothing about one; it is never warned of here, being shown on its own.
 */
export function warnsOfNoConsent(tone: ConsentStandingTone | null | undefined): boolean {
  return tone === "no_consent" || tone === "asked";
}

/** How many of the selected rows the no-consent warning applies to (#1476). */
export function withoutConsentOf(rows: readonly PoolRow[], selection: RowSelectionState): number {
  return rows.filter((row) => selection[row.personId] && warnsOfNoConsent(row.consentTone)).length;
}
