import { request } from "../../../lib/apiClient";
import { CANDIDATES_KEY_PREFIX } from "./candidatesApi";
import type {
  AssessmentAiDecision,
  CandidateScorecard,
  SaveScorecardPayload,
} from "./scorecardTypes";

export const SCORECARD_KEY = (projectId: string, candidateId: string) =>
  [...CANDIDATES_KEY_PREFIX(projectId), "assessment", candidateId] as const;

export const AI_DECISIONS_KEY = (projectId: string, candidateId: string) =>
  [...SCORECARD_KEY(projectId, candidateId), "ai-decisions"] as const;

/**
 * An assessment on any position: what a note or a document filed leaves stale, since whether Assess with AI can draft
 * again turns on what has been filed since it last read.
 */
export function isAnyAssessmentRead(queryKey: readonly unknown[]): boolean {
  const key = SCORECARD_KEY("", "");
  return queryKey[0] === key[0] && queryKey[key.length - 2] === key[key.length - 2];
}

export function getScorecard(projectId: string, candidateId: string, signal?: AbortSignal): Promise<CandidateScorecard> {
  return request<CandidateScorecard>(`/projects/${projectId}/candidates/${candidateId}/assessment`, { signal });
}

export function saveScorecard(
  projectId: string,
  candidateId: string,
  payload: SaveScorecardPayload,
): Promise<CandidateScorecard> {
  return request<CandidateScorecard>(`/projects/${projectId}/candidates/${candidateId}/assessment`, {
    method: "PUT",
    body: payload,
  });
}

/** Assess with AI: drafts every score and section nobody has written, and answers the assessment as it now stands. */
export function assessWithAi(projectId: string, candidateId: string): Promise<CandidateScorecard> {
  return request<CandidateScorecard>(`/projects/${projectId}/candidates/${candidateId}/assessment/ai`, {
    method: "POST",
  });
}

export function getAiDecisions(
  projectId: string,
  candidateId: string,
  signal?: AbortSignal,
): Promise<AssessmentAiDecision[]> {
  return request<AssessmentAiDecision[]>(`/projects/${projectId}/candidates/${candidateId}/assessment/ai-decisions`, {
    signal,
  });
}
