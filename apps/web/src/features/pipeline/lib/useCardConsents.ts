import { useQuery } from "@tanstack/react-query";
import { useMemo } from "react";
import * as positionConsentApi from "../../candidates/api/positionConsentApi";
import type { PositionConsentRow } from "../../candidates/api/types";
import { useConsentTracking } from "../../candidates/lib/useConsentTracking";

export interface CardConsents {
  /** The firm tracks consent: every card draws its mark. */
  on: boolean;
  /** A UAE workspace warns before showing someone with no yes on record; it never refuses. */
  asksBeforeShowing: boolean;
  rowOf: (candidateId: string) => PositionConsentRow | undefined;
}

/**
 * Every candidate's consent on the position, read once for the whole board and only once the firm is known to track
 * it: a seat that cannot read the firm's settings, as a client's cannot, never asks for the staff-only read.
 */
export function useCardConsents(projectId: string): CardConsents {
  const tracking = useConsentTracking();
  const consents = useQuery({
    queryKey: positionConsentApi.POSITION_CONSENTS_KEY(projectId),
    queryFn: ({ signal }) => positionConsentApi.getPositionConsents(projectId, signal),
    enabled: tracking.on,
  });
  const on = tracking.on && consents.data?.trackConsent === true;
  const rows = useMemo(
    () => new Map((consents.data?.rows ?? []).map((row) => [row.candidateId, row])),
    [consents.data],
  );
  return {
    on,
    asksBeforeShowing: on && tracking.firm?.consentRequired === true,
    rowOf: (candidateId) => (on ? rows.get(candidateId) : undefined),
  };
}
