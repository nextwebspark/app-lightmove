import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import * as documentsApi from "../api/documentsApi";
import * as poolApi from "../api/poolApi";
import * as positionConsentApi from "../api/positionConsentApi";
import type { RecordConsentChoicePayload } from "../api/types";
import { invalidateNoteReadsOf } from "./invalidateNoteReads";
import { useDataProtection } from "./useDataProtection";
import { usePersonRecordUpdate } from "./usePersonRecordUpdate";

/**
 * Records a consent choice (V280). The answer files a note, may name evidence files, and a no reaches every position
 * the person is on, so each of those reads is refreshed beside the record the server answers with.
 */
export function useRecordConsentChoice(personId: string) {
  const queryClient = useQueryClient();
  const takeRecord = usePersonRecordUpdate();
  return useMutation({
    mutationFn: (body: RecordConsentChoicePayload) => poolApi.recordConsentChoice(personId, body),
    onSuccess: (record) => {
      takeRecord(record);
      void queryClient.invalidateQueries({ queryKey: positionConsentApi.POSITION_CONSENTS_PREFIX });
      invalidateNoteReadsOf(queryClient, { personId });
      void queryClient.invalidateQueries({ queryKey: documentsApi.DOCUMENTS_KEY({ kind: "person", personId }) });
      void queryClient.invalidateQueries({
        predicate: (query) => documentsApi.isAnyPositionDocumentsRead(query.queryKey),
      });
    },
  });
}

/** Every candidate's consent standing on the position; read only where data protection is offered. */
export function usePositionConsents(projectId: string) {
  const { offered } = useDataProtection();
  return useQuery({
    queryKey: positionConsentApi.POSITION_CONSENTS_KEY(projectId),
    queryFn: ({ signal }) => positionConsentApi.getPositionConsents(projectId, signal),
    enabled: offered,
  });
}
