import { request, requestBlob } from "../../../lib/apiClient";
import type { ConfidentialReport, ConfidentialReportDraftPayload, StartConfidentialReportPayload } from "./types";

/**
 * A candidate's confidential report for one position, from the Assessment tab: started as a draft the server fills,
 * reviewed, kept, created into the person's Documents, or discarded. The position's staff only.
 */

export const CONFIDENTIAL_REPORT_KEY = (projectId: string, candidateId: string) =>
  ["confidential-report", projectId, candidateId] as const;

const reportUrl = (projectId: string, candidateId: string) =>
  `/projects/${projectId}/candidates/${candidateId}/confidential-report`;

export function getConfidentialReport(
  projectId: string,
  candidateId: string,
  signal?: AbortSignal,
): Promise<ConfidentialReport> {
  return request<ConfidentialReport>(reportUrl(projectId, candidateId), { signal });
}

export function startConfidentialReport(
  projectId: string,
  candidateId: string,
  payload: StartConfidentialReportPayload,
): Promise<ConfidentialReport> {
  return request<ConfidentialReport>(reportUrl(projectId, candidateId), { method: "POST", body: payload });
}

export function keepConfidentialReportDraft(
  projectId: string,
  candidateId: string,
  payload: ConfidentialReportDraftPayload,
): Promise<ConfidentialReport> {
  return request<ConfidentialReport>(`${reportUrl(projectId, candidateId)}/draft`, { method: "PUT", body: payload });
}

export function createConfidentialReport(
  projectId: string,
  candidateId: string,
  payload: ConfidentialReportDraftPayload,
): Promise<ConfidentialReport> {
  return request<ConfidentialReport>(`${reportUrl(projectId, candidateId)}/create`, { method: "POST", body: payload });
}

export function discardConfidentialReport(projectId: string, candidateId: string): Promise<void> {
  return request<void>(reportUrl(projectId, candidateId), { method: "DELETE" });
}

/** The created report as a PDF, with the documents pinned at Create after its last page. */
export function downloadConfidentialReportPdf(projectId: string, candidateId: string): Promise<Blob> {
  return requestBlob(`${reportUrl(projectId, candidateId)}/pdf`);
}

/** The draft with the panel's edits, saved nowhere, as a PDF of the report alone. */
export function previewConfidentialReport(
  projectId: string,
  candidateId: string,
  payload: ConfidentialReportDraftPayload,
): Promise<Blob> {
  return requestBlob(`${reportUrl(projectId, candidateId)}/preview`, { method: "POST", body: payload });
}
