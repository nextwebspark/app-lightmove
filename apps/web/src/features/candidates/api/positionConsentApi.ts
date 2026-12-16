import { request } from "../../../lib/apiClient";
import type { PositionConsents } from "./types";

/**
 * Where each candidate's consent answers leave them on a position (V280). Staff-only: the position's WORK_EXECUTE,
 * which no client seat holds.
 */
export const POSITION_CONSENTS_PREFIX = ["position-consents"] as const;
export const POSITION_CONSENTS_KEY = (projectId: string) => [...POSITION_CONSENTS_PREFIX, projectId] as const;

export function getPositionConsents(projectId: string, signal?: AbortSignal): Promise<PositionConsents> {
  return request<PositionConsents>(`/projects/${projectId}/consents`, { signal });
}
