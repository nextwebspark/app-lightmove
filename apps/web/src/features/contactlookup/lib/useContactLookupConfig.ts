import { useQuery } from "@tanstack/react-query";
import { CONTACT_LOOKUP_CONFIG_KEY, getContactLookupConfig, type ContactLookupConfig } from "../api/contactLookupApi";

export const LOOKUP_LOCKED_REASON = "Contact lookup is off for workspaces in your firm's jurisdiction for now";
export const LOOKUP_TURNED_OFF_REASON =
  "Contact lookup is turned off for this workspace. An admin can turn it on in Settings → Data & retention.";

/** Why the Find buttons are drawn disabled (#1480), or null while lookup runs here or is not offered at all. */
export function lookupOffReasonOf(config: ContactLookupConfig | undefined): string | null {
  if (!config?.offered || config.enabled) return null;
  return config.locked ? LOOKUP_LOCKED_REASON : LOOKUP_TURNED_OFF_REASON;
}

/**
 * Whether this workspace looks contacts up: offered at all (no buttons without it), and if offered, the reason the
 * buttons are disabled. A refused or failed read means no buttons rather than buttons that cannot work. A workspace
 * switch clears the cache, and the Settings switch invalidates it.
 */
export function useContactLookupConfig(enabled = true) {
  const config = useQuery({
    queryKey: CONTACT_LOOKUP_CONFIG_KEY,
    queryFn: ({ signal }) => getContactLookupConfig(signal),
    enabled,
    staleTime: 60_000,
  });
  return { config: config.data, offered: config.data?.offered === true, offReason: lookupOffReasonOf(config.data) };
}
