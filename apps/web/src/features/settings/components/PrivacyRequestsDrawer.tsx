import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, LinesSkeleton, buttonClassName, useToast } from "../../../components/ui";
import { Drawer } from "../../../components/ui/Drawer";
import { PanelCloseButton } from "../../../components/ui/PanelCloseButton";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import * as privacyRequestsApi from "../api/privacyRequestsApi";
import type { PrivacyRequest } from "../api/privacyRequestsApi";
import { RIGHT_LABEL, dueOf, howLine, type DueTone } from "../lib/privacyRequests";

const DUE_TONE: Record<DueTone, string> = {
  overdue: "bg-u-offlimits-tint text-u-offlimits",
  soon: "bg-u-signal-tint text-u-signal",
  later: "bg-u-border text-u-text3",
};

/**
 * The open privacy requests, soonest due first (`SettingsDataRetention.dc.html`, `dataDrawer=requests`). Open goes to
 * the person, where Export and Delete answer a copy and a deletion; Mark answered is for anything answered another way.
 */
export function PrivacyRequestsDrawer({ onClose, onLog }: { onClose: () => void; onLog: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const requests = useQuery({
    queryKey: privacyRequestsApi.PRIVACY_REQUESTS_KEY,
    queryFn: ({ signal }) => privacyRequestsApi.getPrivacyRequests(signal),
    refetchOnMount: "always",
  });
  const answer = useMutation({
    mutationFn: (requestId: string) => privacyRequestsApi.markPrivacyRequestAnswered(requestId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: privacyRequestsApi.PRIVACY_REQUESTS_KEY });
      toast("Marked answered. The audit log keeps the record");
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const open = requests.data?.requests ?? [];

  return (
    <Drawer open onClose={onClose} label="Privacy requests" wide>
      <PanelCloseButton onClose={onClose} />
      <div className="flex flex-none flex-wrap items-start gap-2.5 border-b border-u-border px-5 py-4 pr-12">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2">
            <h2 className="text-lead font-semibold text-u-text">Privacy requests</h2>
            {open.length > 0 && (
              <span className="rounded-u-control bg-u-border px-1.5 py-px font-mono text-eyebrow text-u-text2">
                {open.length} open
              </span>
            )}
          </div>
          <p className="mt-0.5 font-mono text-meta text-u-text3">
            Due one month after it arrived. Exporting the person answers a copy; deleting them answers a deletion.
          </p>
        </div>
        <Button variant="secondary" size="sm" onClick={onLog}>
          Log a request
        </Button>
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto px-5 pb-5">
        {requests.isError ? (
          <p className="pt-4 text-note text-u-text3">{messageFor(requests.error)}</p>
        ) : requests.isPending ? (
          <div className="pt-4">
            <LinesSkeleton />
          </div>
        ) : open.length > 0 ? (
          <ul aria-label="Open privacy requests">
            {open.map((request, index) => (
              <RequestRow
                key={request.id}
                request={request}
                today={requests.data.today}
                first={index === 0}
                answering={answer.isPending && answer.variables === request.id}
                onAnswered={() => answer.mutate(request.id)}
              />
            ))}
          </ul>
        ) : (
          <div className="mt-5 rounded-u-card border border-dashed border-u-border-strong bg-u-raised px-5 py-6 text-center">
            <span className="mx-auto mb-2.5 grid size-9 place-items-center rounded-u-card bg-u-direct-tint text-u-direct">
              <Icon d={ICONS.check} size={17} />
            </span>
            <div className="text-note font-semibold text-u-text">No open requests</div>
            <p className="mx-auto mt-1 max-w-[380px] font-mono text-meta text-u-text3">
              A request from someone's privacy page shows here by itself. Log one that came by email or phone.
            </p>
          </div>
        )}
      </div>
    </Drawer>
  );
}

function RequestRow({
  request,
  today,
  first,
  answering,
  onAnswered,
}: {
  request: PrivacyRequest;
  today: string;
  first: boolean;
  answering: boolean;
  onAnswered: () => void;
}) {
  const due = dueOf(request, today);
  return (
    <li className={cn("flex flex-wrap items-center gap-2.5 py-3", !first && "border-t border-u-border")}>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-note font-medium text-u-text">{request.personName ?? "Someone since deleted"}</span>
          <span className={cn("rounded-u-control px-1.5 py-px font-mono text-eyebrow", DUE_TONE[due.tone])}>
            {due.label}
          </span>
        </div>
        <div className="mt-0.5 text-note text-u-text2">{RIGHT_LABEL[request.right]}</div>
        <div className="truncate font-mono text-meta text-u-text3">{howLine(request)}</div>
      </div>
      {request.personId && (
        <Link
          to={`/candidates?person=${encodeURIComponent(request.personId)}`}
          className={buttonClassName("secondary", "h-7 px-2.5 text-meta")}
        >
          Open
        </Link>
      )}
      <Button variant="secondary" size="xs" loading={answering} onClick={onAnswered}>
        Mark answered
      </Button>
    </li>
  );
}
