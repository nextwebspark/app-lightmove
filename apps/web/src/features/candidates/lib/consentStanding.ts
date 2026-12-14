import type { RowSelectionState } from "@tanstack/react-table";
import type { ConsentStandingTone, PoolRow } from "../api/types";

/**
 * Whether adding someone to a position warns of no consent (#1476): nothing in force, an ask unanswered, or a yes for
 * named roles only. A yes for a role can only be recorded on a position they are already on, so it never covers a new
 * one; a yes for all roles covers every position. Do not contact is shown on its own, never warned of here.
 */
export function lacksConsentForNewPosition(tone: ConsentStandingTone | null | undefined): boolean {
  return tone === "no_consent" || tone === "asked" || tone === "for_a_position";
}

/** How many of the selected rows adding to `projectId` warns of; anyone already on it is not added. */
export function withoutConsentOf(rows: readonly PoolRow[], selection: RowSelectionState, projectId: string): number {
  return rows.filter(
    (row) =>
      selection[row.personId] &&
      lacksConsentForNewPosition(row.consentTone) &&
      !row.positions.some((position) => position.projectId === projectId),
  ).length;
}
