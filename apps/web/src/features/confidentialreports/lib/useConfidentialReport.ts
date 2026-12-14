import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { DocumentScope } from "../../candidates/api/documentsApi";
import { usePersonDocuments } from "../../candidates/lib/usePersonDocuments";
import {
  CONFIDENTIAL_REPORT_KEY,
  createConfidentialReport,
  discardConfidentialReport,
  getConfidentialReport,
  keepConfidentialReportDraft,
  previewConfidentialReport,
  startConfidentialReport,
} from "../api/confidentialReportApi";
import type {
  ConfidentialReport,
  ConfidentialReportDraftPayload,
  ConfidentialReportStatus,
  StartConfidentialReportPayload,
} from "../api/types";
import { pollingWhile } from "./polling";

/** How often the card looks again while the server drafts. */
const DRAFTING_POLL_MS = 2000;

export function isDrafting(status: ConfidentialReportStatus | undefined): boolean {
  return status === "queued" || status === "running";
}

/**
 * A candidate's report on the position, polled while the server drafts it, with its four actions. Each answer
 * replaces the cached report; a create also refreshes the person's documents, where the report now is.
 */
export function useConfidentialReport(projectId: string, candidateId: string) {
  const queryClient = useQueryClient();
  const key = CONFIDENTIAL_REPORT_KEY(projectId, candidateId);
  const scope: DocumentScope = { kind: "position", projectId, candidateId };
  const documents = usePersonDocuments(scope, false);

  const report = useQuery({
    queryKey: key,
    queryFn: ({ signal }) => getConfidentialReport(projectId, candidateId, signal),
    refetchInterval: pollingWhile<ConfidentialReport>((report) => isDrafting(report?.status), DRAFTING_POLL_MS),
  });

  const settle = (answer: ConfidentialReport) => queryClient.setQueryData(key, answer);

  const start = useMutation({
    mutationFn: (payload: StartConfidentialReportPayload) =>
      startConfidentialReport(projectId, candidateId, {
        ...payload,
        version: queryClient.getQueryData<ConfidentialReport>(key)?.version ?? null,
      }),
    onSuccess: settle,
    onError: () => void queryClient.invalidateQueries({ queryKey: key }),
  });
  const keep = useMutation({
    mutationFn: (payload: ConfidentialReportDraftPayload) =>
      keepConfidentialReportDraft(projectId, candidateId, payload),
    onSuccess: settle,
    onError: () => void queryClient.invalidateQueries({ queryKey: key }),
  });
  const create = useMutation({
    mutationFn: (payload: ConfidentialReportDraftPayload) => createConfidentialReport(projectId, candidateId, payload),
    onSuccess: (answer) => {
      settle(answer);
      documents.refresh();
    },
    onError: () => void queryClient.invalidateQueries({ queryKey: key }),
  });
  const discard = useMutation({
    mutationFn: () => discardConfidentialReport(projectId, candidateId),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: key }),
  });
  const preview = useMutation({
    mutationFn: (payload: ConfidentialReportDraftPayload) => previewConfidentialReport(projectId, candidateId, payload),
  });

  return { report, start, keep, create, discard, preview, scope };
}

export type ConfidentialReportActions = ReturnType<typeof useConfidentialReport>;
