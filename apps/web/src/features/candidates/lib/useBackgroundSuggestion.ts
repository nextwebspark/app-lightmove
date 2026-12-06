import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import { isBillingRefusal } from "../../billing/lib/billingView";
import * as candidatesApi from "../api/candidatesApi";
import { PERSON_TIMELINE_KEY } from "../api/personCrmApi";
import type { Candidate } from "../api/types";
import { candidatesWording } from "../wording";

/**
 * The Background section's Suggest with AI — offered only while years of experience or seniority is still missing.
 * Staff-only: never offered without `canWrite`.
 */
export function useBackgroundSuggestion(
  projectId: string,
  candidate: Candidate,
  canWrite: boolean,
  onSaved: (candidate: Candidate) => void,
) {
  const queryClient = useQueryClient();
  const toast = useToast();

  const suggestion = useMutation({
    mutationFn: () => candidatesApi.suggestBackground(projectId, candidate.id),
    onSuccess: (saved) => {
      onSaved(saved);
      void queryClient.invalidateQueries({ queryKey: PERSON_TIMELINE_KEY(projectId, candidate.id) });
      toast(candidatesWording.text("useBackgroundSuggestion.theAiHasReadTheToast"));
    },
    onError: (error) => {
      if (!isBillingRefusal(error)) toast.error(messageFor(error));
    },
  });

  const isOffered = canWrite && (candidate.yearsExperience === null || candidate.seniority === null);

  return {
    isOffered,
    isSuggesting: suggestion.isPending,
    suggest: () => suggestion.mutate(),
  };
}
