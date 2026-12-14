import { useQuery } from "@tanstack/react-query";
import * as candidatePrivacyApi from "../api/candidatePrivacyApi";
import type { CandidatePrivacySettings } from "../api/candidatePrivacyApi";
import { useDataProtection } from "./useDataProtection";

export interface ConsentTracking {
  /** The people controls are offered and the firm tracks consent (V280); false while either read is pending. */
  on: boolean;
  /** An email can ask for it too: the firm's name, contact and notice are set. */
  canAsk: boolean;
  firm: CandidatePrivacySettings | undefined;
}

export function useConsentTracking(): ConsentTracking {
  const { offered } = useDataProtection();
  const settings = useQuery({
    queryKey: candidatePrivacyApi.CANDIDATE_PRIVACY_KEY,
    queryFn: ({ signal }) => candidatePrivacyApi.getCandidatePrivacy(signal),
    enabled: offered,
  });
  const firm = settings.data;
  const on = offered && firm?.trackConsent === true;
  return { on, canAsk: on && firm?.readyForNotices === true, firm };
}
