import { useQuery } from "@tanstack/react-query";
import { CANDIDATES_KEY_PREFIX } from "../../candidates/api/candidatesApi";
import * as triageApi from "../api/triageApi";

/**
 * Everyone mapped across the ticked companies, on every stage; undefined until read. Kept under the candidates key so
 * a refused removal's recount reads it again. A refused read counts as nobody: the server refuses a removal taking
 * more than it was told, so guessing low removes no one unannounced.
 */
export function useExecutivesAcross(projectId: string, triageCompanyIds: readonly string[] | null): number | undefined {
  const { data, isError } = useQuery({
    queryKey: [...CANDIDATES_KEY_PREFIX(projectId), "across", triageCompanyIds],
    queryFn: () => triageApi.countExecutivesAcross(projectId, [...(triageCompanyIds ?? [])]),
    enabled: triageCompanyIds !== null && triageCompanyIds.length > 0,
  });
  if (triageCompanyIds === null) return undefined;
  if (isError) return 0;
  return data;
}
