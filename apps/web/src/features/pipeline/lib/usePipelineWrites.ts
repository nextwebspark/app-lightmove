import { useMutation, useQueryClient, type QueryClient, type QueryKey } from "@tanstack/react-query";
import { useToast } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import { useProjectRowsChanged } from "../../../lib/projectRows";
import * as candidatesApi from "../../candidates/api/candidatesApi";
import * as pipelineApi from "../api/pipelineApi";
import type { PipelinePage, PipelineRow, PipelineStageCount } from "../api/types";
import type { BoardPlacement } from "./pipelineView";
import { pipelineWording } from "../wording";

type Snapshot = [QueryKey, PipelinePage | undefined][];

/** One row changed in every cached read of the position's pipeline; the snapshot puts them back. */
function patchRow(
  queryClient: QueryClient,
  projectId: string,
  candidateId: string,
  patch: (row: PipelineRow) => PipelineRow,
): Snapshot {
  const snapshot = queryClient.getQueriesData<PipelinePage>({ queryKey: pipelineApi.PIPELINE_KEY_PREFIX(projectId) });
  for (const [key, page] of snapshot) {
    if (!page?.rows) continue;
    queryClient.setQueryData<PipelinePage>(key, {
      ...page,
      rows: page.rows.map((row) => (row.candidateId === candidateId ? patch(row) : row)),
    });
  }
  return snapshot;
}

function restore(queryClient: QueryClient, snapshot: Snapshot) {
  for (const [key, page] of snapshot) queryClient.setQueryData(key, page);
}

/** Shown to the client or kept internal, flipped at once and put back if the server refuses it. */
export function useClientVisibility(projectId: string) {
  const queryClient = useQueryClient();
  const toast = useToast();
  return useMutation({
    mutationFn: ({ candidateId, clientVisible }: { candidateId: string; clientVisible: boolean }) =>
      pipelineApi.setClientVisibility(projectId, candidateId, clientVisible),
    onMutate: async ({ candidateId, clientVisible }) => {
      await queryClient.cancelQueries({ queryKey: pipelineApi.PIPELINE_KEY_PREFIX(projectId) });
      return patchRow(queryClient, projectId, candidateId, (row) => ({ ...row, clientVisible }));
    },
    onError: (error, _variables, snapshot) => {
      if (snapshot) restore(queryClient, snapshot);
      toast.error(messageFor(error));
    },
    onSuccess: (saved) => {
      patchRow(queryClient, projectId, saved.candidateId, () => saved);
    },
  });
}

/**
 * A card dropped on the board: the status write when it changes stage, then the rank write that puts it where it
 * was dropped, as one mutation so no refetch lands between them. The board shows the new order at once.
 */
export function useBoardMove(projectId: string, queryKey: QueryKey) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const rowsChanged = useProjectRowsChanged();
  return useMutation({
    mutationFn: async (placement: BoardPlacement) => {
      const saved = placement.status
        ? await candidatesApi.changeCandidateStatus(projectId, placement.candidateId, placement.status, placement.reason ?? null)
        : null;
      if (!placement.move) return { saved, rankRefused: null };
      try {
        await pipelineApi.movePipelineRank(projectId, placement.candidateId, placement.move);
        return { saved, rankRefused: null };
      } catch (error) {
        if (!saved) throw error;
        return { saved, rankRefused: error };
      }
    },
    onMutate: async (placement) => {
      await queryClient.cancelQueries({ queryKey: pipelineApi.PIPELINE_KEY_PREFIX(projectId) });
      const previous = queryClient.getQueryData<PipelinePage>(queryKey);
      if (previous) {
        queryClient.setQueryData<PipelinePage>(queryKey, {
          ...previous,
          ...recounted(previous, placement),
          rows: placement.rows,
        });
      }
      return previous;
    },
    onError: (error, _placement, previous) => {
      if (previous) queryClient.setQueryData(queryKey, previous);
      toast.error(messageFor(error));
    },
    onSuccess: ({ saved, rankRefused }, { stageLabel }) => {
      if (rankRefused) toast.error(messageFor(rankRefused));
      else if (saved) toast(pipelineWording.text("usePipelineWrites.movedToToast", {
        fullName: saved.fullName,
        stageLabel,
        statusLabel: saved.statusLabel ?? saved.status,
      }));
    },
    onSettled: (_result, _error, placement) => {
      void rowsChanged(projectId);
      // The drawer's Why line reads its own list, outside the rows' prefix. A status write gives a reason or, back in
      // process, clears one; a reorder within a column touches neither.
      if (placement.status) {
        void queryClient.invalidateQueries({ queryKey: candidatesApi.EXIT_REASONS_OF_KEY(projectId) });
      }
    },
  });
}

/** A stage counts its rows in process; one out of process counts as inactive instead, whatever its stage. */
function recounted(
  page: PipelinePage,
  placement: BoardPlacement,
): { stageCounts: PipelineStageCount[]; inactiveCount: number } {
  const slotOf = (row: PipelineRow | undefined) =>
    row === undefined ? undefined : row.outOfProcess ? null : row.pipelineStage.key;
  const from = slotOf(page.rows.find((row) => row.candidateId === placement.candidateId));
  const to = slotOf(placement.rows.find((row) => row.candidateId === placement.candidateId));
  const unchanged = { stageCounts: page.stageCounts, inactiveCount: page.inactiveCount };
  if (from === undefined || to === undefined || from === to) return unchanged;
  return {
    stageCounts: page.stageCounts.map((stage) =>
      stage.key === from ? { ...stage, count: stage.count - 1 } : stage.key === to ? { ...stage, count: stage.count + 1 } : stage,
    ),
    inactiveCount: page.inactiveCount + (to === null ? 1 : 0) - (from === null ? 1 : 0),
  };
}
