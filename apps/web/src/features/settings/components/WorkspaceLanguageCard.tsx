import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { Button, Field, useToast } from "../../../components/ui";
import { ListboxSelect } from "../../../components/ui/ListboxSelect";
import { messageFor } from "../../../lib/errorCodes";
import { languageSelectOptions } from "../../../lib/language/languageOptions";
import { ENGLISH } from "../../../lib/language/languages";
import { applyLanguage } from "../../../lib/language/languageStore";
import { useShownLanguages } from "../../../lib/language/useShownLanguages";
import { useAuth } from "../../auth/AuthProvider";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import { settingsWording } from "../wording";
import { LanguageBetaNote } from "./LanguageBetaNote";

/** Settings → General's Language: what the workspace reads in, until a member chooses their own in Settings → Profile. */
export function WorkspaceLanguageCard({ workspaceName, language }: { workspaceName: string; language: string }) {
  const { user, reload } = useAuth();
  const queryClient = useQueryClient();
  const toast = useToast();
  const shown = useShownLanguages();
  const [chosen, setChosen] = useState(language);
  const options = useMemo(() => languageSelectOptions(shown), [shown]);
  const held = shown.find((shownLanguage) => shownLanguage.code === chosen);

  const save = useMutation({
    mutationFn: () => workspaceApi.updateLanguage(chosen === ENGLISH.code ? null : chosen),
    onSuccess: async (workspace) => {
      queryClient.setQueryData(workspaceApi.WORKSPACE_KEY, workspace);
      try {
        await reload();
      } catch {
        // The language is saved whatever the summary's refresh does; the page still loads again in it.
      }
      toast(settingsWording.text("workspaceLanguageCard.languageSavedToast"));
      applyLanguage(user?.language.own ?? chosen, { now: true });
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  return (
    <section aria-labelledby="workspace-language" className="mt-4 rounded-u-card border border-u-border bg-u-raised p-5">
      <div className="mb-4">
        <h2 id="workspace-language" className="text-sm font-semibold">
          Language
        </h2>
        <p className="mt-0.5 font-mono text-meta text-u-text3">
          {settingsWording.text("workspaceLanguageCard.whatWorkspaceReadsIn", { workspaceName })}
        </p>
      </div>

      <div className="max-w-[340px]">
        <Field label="Workspace language" hint={settingsWording.text("workspaceLanguageCard.newMembersStartInThis")}>
          <ListboxSelect
            aria-label="Workspace language"
            value={chosen}
            options={options}
            onChange={setChosen}
            className="bg-u-surface"
          />
        </Field>
        {held?.status === "BETA" && (
          <LanguageBetaNote>
            {settingsWording.text("workspaceLanguageCard.languageIsInBeta", { language: held.name })}
          </LanguageBetaNote>
        )}
      </div>

      <div className="mt-5 flex justify-end">
        <Button loading={save.isPending} disabled={chosen === language} onClick={() => save.mutate()}>
          Save language
        </Button>
      </div>
    </section>
  );
}
