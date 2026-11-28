import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Toggle, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import * as externalWritesApi from "../api/externalWritesApi";
import type { ExternalWrites } from "../api/externalWritesApi";

const SWITCHES: readonly { key: keyof ExternalWrites; label: string; note: string }[] = [
  {
    key: "publicApi",
    label: "Changes through API keys",
    note: "Keys holding a write scope may change positions, companies, executives, tasks, documents, notes and tags.",
  },
  {
    key: "mcp",
    label: "Changes through AI apps",
    note: "AI apps connected over MCP may make the same changes. Removing an executive is never offered to an AI app.",
  },
];

/** The admin's two switches above the keys (`SettingsApiKeys.dc.html`): a key's write scope is its owner's choice, these are the admin's. */
export function ExternalWritesPanel() {
  const queryClient = useQueryClient();
  const toast = useToast();
  const settings = useQuery({
    queryKey: externalWritesApi.EXTERNAL_WRITES_KEY,
    queryFn: ({ signal }) => externalWritesApi.externalWrites(signal),
  });
  const change = useMutation({
    mutationFn: (payload: ExternalWrites) => externalWritesApi.changeExternalWrites(payload),
    onSuccess: (saved) => queryClient.setQueryData(externalWritesApi.EXTERNAL_WRITES_KEY, saved),
    onError: (error) => toast.error(messageFor(error)),
  });

  if (settings.isError) {
    return (
      <p role="alert" className="mb-[18px] text-body text-u-text3">
        {messageFor(settings.error)}
      </p>
    );
  }
  if (!settings.isSuccess) return null;
  const current = change.isPending && change.variables ? change.variables : settings.data;

  return (
    <section
      aria-label="Changes from outside Uncava"
      className="mb-[18px] divide-y divide-u-border rounded-u-card border border-u-border bg-u-raised px-4 py-1"
    >
      {SWITCHES.map((row) => (
        <div key={row.key} className="flex items-start gap-3.5 py-3">
          <div className="min-w-0 flex-1">
            <div className="text-body font-medium text-u-text">{row.label}</div>
            <div className="mt-0.5 font-mono text-meta text-u-text3">{row.note}</div>
          </div>
          <span className="font-mono text-meta text-u-text3">{current[row.key] ? "Allowed" : "Off"}</span>
          <Toggle
            label={row.label}
            checked={current[row.key]}
            disabled={change.isPending}
            onChange={(checked) => change.mutate({ ...current, [row.key]: checked })}
          />
        </div>
      ))}
    </section>
  );
}
