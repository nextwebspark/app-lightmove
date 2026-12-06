import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Toggle, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import * as contactLookupApi from "../../contactlookup/api/contactLookupApi";
import { useContactLookupConfig } from "../../contactlookup/lib/useContactLookupConfig";
import { settingsWording } from "../wording";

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
      toast(saved.enabled
        ? settingsWording.text("contactLookupCard.contactLookupTurnedOnToast")
        : settingsWording.text("contactLookupCard.contactLookupTurnedOffToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  if (!config?.offered) return null;
  const { enabled, locked } = config;

  return (
    <section aria-label="Contact lookup" className="mt-4 rounded-u-card border border-u-border bg-u-raised p-5">
      <div className="text-body font-semibold text-u-text">Contact lookup</div>
      <p className="mt-0.5 font-mono text-meta text-u-text3">
        {settingsWording.text("contactLookupCard.whetherYourTeamMayLook")}
      </p>
      <div className="mt-3.5 flex items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="text-note font-medium text-u-text">{LABEL}</div>
          <p className="mt-0.5 text-note text-u-text3">
            {settingsWording.text("contactLookupCard.letsAConsultantLookUp")}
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
          <span>{settingsWording.text("contactLookupCard.offForWorkspacesInYour")}</span>
        </div>
      ) : (
        <p className="mt-2.5 font-mono text-meta text-u-text3">
          {settingsWording.text("contactLookupCard.turningItOffKeepsEvery")}
        </p>
      )}
    </section>
  );
}
