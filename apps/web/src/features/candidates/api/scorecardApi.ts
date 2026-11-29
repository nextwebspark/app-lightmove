import { request } from "../../../lib/apiClient";
import { CANDIDATES_KEY_PREFIX } from "./candidatesApi";
import type {
  AssessmentAiDecision,
  CandidateScorecard,
  ConfirmAiDraftPayload,
  SaveScorecardPayload,
} from "./scorecardTypes";

export const SCORECARD_KEY = (projectId: string, candidateId: string) =>
  [...CANDIDATES_KEY_PREFIX(projectId), "assessment", candidateId] as const;

export const AI_DECISIONS_KEY = (projectId: string, candidateId: string) =>
  [...SCORECARD_KEY(projectId, candidateId), "ai-decisions"] as const;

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

/** Confirm: one AI draft adopted as it stands. A stale version is refused, as a save is. */
export function confirmAiDraft(
  projectId: string,
  candidateId: string,
  payload: ConfirmAiDraftPayload,
): Promise<CandidateScorecard> {
  return request<CandidateScorecard>(`/projects/${projectId}/candidates/${candidateId}/assessment/confirm`, {
    method: "POST",
    body: payload,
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
