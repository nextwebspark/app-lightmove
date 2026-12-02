import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Toggle, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import * as contactLookupApi from "../../contactlookup/api/contactLookupApi";

const LABEL = "Find email and phone";

/**
 * Settings → Data & retention's Contact lookup (#1480): the admin's switch for the paid private email and phone
 * lookup. Drawn only where the deployment offers lookup at all. A UAE workspace has it held off by Uncava, so the switch
 * reads off and cannot be turned on.
 */
export function ContactLookupCard() {
  const queryClient = useQueryClient();
  const toast = useToast();
  const config = useQuery({
    queryKey: contactLookupApi.CONTACT_LOOKUP_CONFIG_KEY,
    queryFn: ({ signal }) => contactLookupApi.getContactLookupConfig(signal),
  });
  const change = useMutation({
    mutationFn: (enabled: boolean) => contactLookupApi.updateContactLookup(enabled),
    onSuccess: (saved) => {
      queryClient.setQueryData(contactLookupApi.CONTACT_LOOKUP_CONFIG_KEY, saved);
      toast(saved.enabled ? "Contact lookup turned on" : "Contact lookup turned off");
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  if (!config.data?.offered) return null;
  const { enabled, locked } = config.data;

  return (
    <section aria-label="Contact lookup" className="mt-4 rounded-u-card border border-u-border bg-u-raised p-5">
      <div className="text-body font-semibold text-u-text">Contact lookup</div>
      <p className="mt-0.5 font-mono text-meta text-u-text3">
        Whether your team may look up a person's private email and phone.
      </p>
      <div className="mt-3.5 flex items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="text-note font-medium text-u-text">{LABEL}</div>
          <p className="mt-0.5 text-note text-u-text3">
            Lets a consultant look up a person's private email and phone from their LinkedIn profile. Each lookup uses
            credits.
          </p>
        </div>
        <Toggle
          label={LABEL}
          checked={enabled}
          disabled={locked || change.isPending}
          onChange={(next) => {
            if (!change.isPending) change.mutate(next);
          }}
        />
      </div>
      {locked ? (
        <div className="mt-3.5 flex gap-2.5 rounded-u-chip border border-u-border bg-u-surface px-3 py-2.5 font-mono text-meta text-u-text2">
          <Icon d={ICONS.info} size={15} className="mt-px flex-none text-u-text3" />
          <span>
            Off for UAE workspaces until the data provider confirms in writing how it collected these details. Uncava
            turns it back on once that is settled.
          </span>
        </div>
      ) : (
        <p className="mt-2.5 font-mono text-meta text-u-text3">Turning it off keeps every email and phone already found.</p>
      )}
    </section>
  );
}
