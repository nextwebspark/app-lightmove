import { useQuery } from "@tanstack/react-query";
import { CANDIDATES_KEY_PREFIX } from "../../candidates/api/candidatesApi";
import * as triageApi from "../api/triageApi";

/** What a bulk confirmation names: `count` undefined until read, and never guessed when the read `failed`. */
export interface ExecutivesAcross {
  count: number | undefined;
  failed: boolean;
}

/**
 * Everyone mapped across the ticked companies, on every stage. Kept under the candidates key so a refused removal's
 * recount reads it again.
 */
export function useExecutivesAcross(projectId: string, triageCompanyIds: readonly string[] | null): ExecutivesAcross {
  const { data, isError } = useQuery({
    queryKey: [...CANDIDATES_KEY_PREFIX(projectId), "across", triageCompanyIds],
    queryFn: () => triageApi.countExecutivesAcross(projectId, [...(triageCompanyIds ?? [])]),
    enabled: triageCompanyIds !== null && triageCompanyIds.length > 0,
  });
  return { count: triageCompanyIds === null ? undefined : data, failed: isError };
}
