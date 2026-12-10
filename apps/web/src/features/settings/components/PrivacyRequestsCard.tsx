import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Button } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { dataRetentionDocsUrl } from "../../../lib/links";
import { useAddressedPanel } from "../../../lib/useAddressedPanel";
import * as privacyRequestsApi from "../api/privacyRequestsApi";
import { openSummary, pressingFlag } from "../lib/privacyRequests";
import { RETENTION_LIST_PARAM } from "./CandidateRetentionCard";
import { LogPrivacyRequestModal } from "./LogPrivacyRequestModal";
import { PrivacyRequestsDrawer } from "./PrivacyRequestsDrawer";
import { SettingsCard } from "./SettingsCard";

/** `?list=requests`, beside the retention card's own lists. */
export const PRIVACY_REQUESTS_LIST = "requests";

/**
 * What people asked the firm to do with their data, each answered within one month (`SettingsDataRetention.dc.html`,
 * Privacy requests): a count and what is pressing here, the open ones in a drawer, and logging one that came by email,
 * phone or letter. Read afresh on every visit: an export or a deletion on the person answers one elsewhere.
 */
export function PrivacyRequestsCard() {
  const list = useAddressedPanel(RETENTION_LIST_PARAM);
  const [logging, setLogging] = useState(false);
  const requests = useQuery({
    queryKey: privacyRequestsApi.PRIVACY_REQUESTS_KEY,
    queryFn: ({ signal }) => privacyRequestsApi.getPrivacyRequests(signal),
    refetchOnMount: "always",
  });
  const flag = requests.isSuccess ? pressingFlag(requests.data.requests, requests.data.today) : null;

  return (
    <SettingsCard
      title="Privacy requests"
      description="What people asked you to do with their data. Answer each within one month."
      learnMoreHref={dataRetentionDocsUrl("privacy-requests")}
      footerAction={
        <Button variant="secondary" size="sm" onClick={() => setLogging(true)}>
          Log a request
        </Button>
      }
    >
      <div className="mt-3.5 rounded-u-chip border border-u-border bg-u-surface">
        <div className="flex flex-wrap items-center gap-3 px-3 py-2.5">
          <div className="min-w-0 flex-1">
            <div className="text-note font-medium text-u-text">Open requests</div>
            <div className="mt-0.5 min-h-4 font-mono text-meta text-u-text3">
              {requests.isError
                ? messageFor(requests.error)
                : requests.isSuccess
                  ? openSummary(requests.data.requests)
                  : null}
            </div>
          </div>
          {flag && (
            <span
              className={cn(
                "rounded-u-control px-1.5 py-px font-mono text-eyebrow",
                flag.tone === "overdue" ? "bg-u-offlimits-tint text-u-offlimits" : "bg-u-signal-tint text-u-signal",
              )}
            >
              {flag.label}
            </span>
          )}
          <Button variant="secondary" size="sm" onClick={() => list.open(PRIVACY_REQUESTS_LIST)}>
            Review
          </Button>
        </div>
      </div>

      {list.value === PRIVACY_REQUESTS_LIST && (
        <PrivacyRequestsDrawer onClose={list.close} onLog={() => setLogging(true)} />
      )}
      {logging && <LogPrivacyRequestModal today={requests.data?.today} onClose={() => setLogging(false)} />}
    </SettingsCard>
  );
}
