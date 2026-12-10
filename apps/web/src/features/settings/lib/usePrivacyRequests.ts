import { useQuery } from "@tanstack/react-query";
import * as privacyRequestsApi from "../api/privacyRequestsApi";

/** Read afresh on every visit: an export or a deletion on the person answers one away from this screen. */
export function usePrivacyRequests() {
  return useQuery({
    queryKey: privacyRequestsApi.PRIVACY_REQUESTS_KEY,
    queryFn: ({ signal }) => privacyRequestsApi.getPrivacyRequests(signal),
    refetchOnMount: "always",
  });
}
