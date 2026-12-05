import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Toggle, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import { dataRetentionDocsUrl } from "../../../lib/links";
import * as contactLookupApi from "../../contactlookup/api/contactLookupApi";
import { useContactLookupConfig } from "../../contactlookup/lib/useContactLookupConfig";
import { SettingsCard } from "./SettingsCard";

const LABEL = "Find email and phone";

/**
 * Settings → Data & retention's Contact lookup (#1480): the admin's switch for the paid private email and phone
 * lookup. Drawn only where the deployment offers lookup at all. A jurisdiction the deployment holds off (the UAE's three
 * by default) reads off and cannot be turned on.
 */
export function ContactLookupCard() {
  const queryClient = useQueryClient();
  const toast = useToast();
  const { config } = useContactLookupConfig();
  const change = useMutation({
    mutationFn: (enabled: boolean) => contactLookupApi.updateContactLookup(enabled),
    onSuccess: (saved) => {
      queryClient.setQueryData(contactLookupApi.CONTACT_LOOKUP_CONFIG_KEY, saved);
      toast(saved.enabled ? "Contact lookup turned on" : "Contact lookup turned off");
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  if (!config?.offered) return null;
  const { enabled, locked } = config;

  return (
    <SettingsCard
      title="Contact lookup"
      description="Whether your team may look up a person's private email and phone."
      learnMoreHref={dataRetentionDocsUrl("contact-lookup")}
    >
      <div className="mt-3.5 flex items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="text-note font-medium text-u-text">{LABEL}</div>
          <p className="mt-0.5 text-note text-u-text3">From a LinkedIn profile. Each lookup uses credits.</p>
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
      {locked && (
        <p className="mt-2.5 font-mono text-meta text-u-signal">
          Held off in your jurisdiction for now. Uncava turns it back on.
        </p>
      )}
    </SettingsCard>
  );
}
