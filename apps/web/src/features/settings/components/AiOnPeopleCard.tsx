import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Toggle, useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import type { AiControls } from "../../workspace/api/types";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import { AI_SWITCHES } from "../lib/aiOnPeople";
import { settingsWording } from "../wording";

/** Settings → Data & retention's AI on people (#922): what the AI may do with the workspace's people. */
export function AiOnPeopleCard({ controls }: { controls: AiControls }) {
  const queryClient = useQueryClient();
  const toast = useToast();

  const change = useMutation({
    mutationFn: (next: AiControls) => workspaceApi.changeAiControls(next),
    onSuccess: (saved) => {
      queryClient.setQueryData(workspaceApi.WORKSPACE_KEY, saved);
      toast(settingsWording.text("aiOnPeopleCard.aiOnPeopleSavedToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const handleToggle = (key: keyof AiControls, next: boolean) => {
    if (change.isPending) return;
    change.mutate({ ...controls, [key]: next });
  };

  return (
    <section aria-label="AI on people" className="rounded-u-card border border-u-border bg-u-raised p-5">
      <div className="text-body font-semibold text-u-text">AI on people</div>
      <p className="mt-0.5 font-mono text-meta text-u-text3">
        {settingsWording.text("aiOnPeopleCard.whatTheAiMayWork")}
      </p>
      <ul className="mt-3.5 flex flex-col divide-y divide-u-border">
        {AI_SWITCHES.map((item) => (
          <li key={item.key} className="flex items-start justify-between gap-4 py-3 first:pt-0 last:pb-0">
            <div className="min-w-0">
              <div className="text-note font-medium text-u-text">{item.label}</div>
              <p className="mt-0.5 text-note text-u-text3">{item.description}</p>
            </div>
            <Toggle
              label={item.label}
              checked={controls[item.key]}
              disabled={change.isPending}
              onChange={(next) => handleToggle(item.key, next)}
            />
          </li>
        ))}
      </ul>
      <div className="mt-3.5 flex gap-2.5 rounded-u-chip border border-u-border bg-u-surface px-3 py-2.5 font-mono text-meta text-u-text2">
        <Icon d={ICONS.info} size={15} className="mt-px flex-none text-u-text3" />
        <span>{settingsWording.text("aiOnPeopleCard.aConsultantReviewsEverySuggestion")}</span>
      </div>
      <p className="mt-3 text-note text-u-text3">{settingsWording.text("aiOnPeopleCard.uncavaNeverGuessesAPersons")}</p>
    </section>
  );
}
