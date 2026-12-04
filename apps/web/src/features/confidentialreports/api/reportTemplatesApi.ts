import { request, requestBlob } from "../../../lib/apiClient";
import type {
  ReportPreviewFormat,
  ReportTemplate,
  ReportTemplateChange,
  ReportTemplateSummary,
  TemplateLeftoverDecision,
  TemplatePartChange,
} from "./types";

/**
 * A workspace's own confidential report templates: uploaded, read once, confirmed part by part, published. The list
 * is any staff member's; everything else an admin's (`REPORT_TEMPLATE_MANAGE`).
 */

export const REPORT_TEMPLATES_KEY = ["report-templates"] as const;

export function reportTemplateKey(templateId: string) {
  return ["report-templates", templateId] as const;
}

const TEMPLATES = "/report-templates";

const urlOf = (templateId: string) => `${TEMPLATES}/${encodeURIComponent(templateId)}`;

export function listReportTemplates(signal?: AbortSignal): Promise<ReportTemplateSummary[]> {
  return request<ReportTemplateSummary[]>(TEMPLATES, { signal });
}

export function getReportTemplate(templateId: string, signal?: AbortSignal): Promise<ReportTemplate> {
  return request<ReportTemplate>(urlOf(templateId), { signal });
}

export function uploadReportTemplate(file: File, name?: string): Promise<ReportTemplate> {
  const form = new FormData();
  form.append("file", file);
  if (name?.trim()) form.append("name", name.trim());
  return request<ReportTemplate>(TEMPLATES, { method: "POST", body: form });
}

export function replaceTemplateFile(templateId: string, file: File): Promise<ReportTemplate> {
  const form = new FormData();
  form.append("file", file);
  return request<ReportTemplate>(`${urlOf(templateId)}/file`, { method: "PUT", body: form });
}

export function changeReportTemplate(templateId: string, change: ReportTemplateChange): Promise<ReportTemplate> {
  return request<ReportTemplate>(urlOf(templateId), { method: "PATCH", body: change });
}

export function readTemplateAgain(templateId: string, version: number, hint: string): Promise<ReportTemplate> {
  return request<ReportTemplate>(`${urlOf(templateId)}/read-again`, {
    method: "POST",
    body: { version, hint: hint.trim() || null },
  });
}

export function changeTemplatePart(templateId: string, partId: string, change: TemplatePartChange) {
  return request<ReportTemplate>(`${urlOf(templateId)}/parts/${encodeURIComponent(partId)}`, {
    method: "PUT",
    body: change,
  });
}

export function confirmTemplatePart(templateId: string, partId: string, version: number) {
  return request<ReportTemplate>(`${urlOf(templateId)}/parts/${encodeURIComponent(partId)}/confirm`, {
    method: "POST",
    body: { version },
  });
}

export function changeTemplateChoice(templateId: string, choiceId: string, version: number, keep: number) {
  return request<ReportTemplate>(`${urlOf(templateId)}/choices/${encodeURIComponent(choiceId)}`, {
    method: "PUT",
    body: { version, keep },
  });
}

export function changeTemplateRating(
  templateId: string,
  version: number,
  levels: string[],
  bands: number[],
  examples: boolean,
) {
  return request<ReportTemplate>(`${urlOf(templateId)}/rating`, {
    method: "PUT",
    body: { version, levels, bands, examples },
  });
}

export function changeTemplateRepeat(templateId: string, repeatId: string, version: number, keepExamples: boolean) {
  return request<ReportTemplate>(`${urlOf(templateId)}/repeats/${encodeURIComponent(repeatId)}`, {
    method: "PUT",
    body: { version, keepExamples },
  });
}

export function decideTemplateLeftovers(
  templateId: string,
  version: number,
  paragraphs: string[],
  decision: TemplateLeftoverDecision,
) {
  return request<ReportTemplate>(`${urlOf(templateId)}/leftovers`, {
    method: "PUT",
    body: { version, paragraphs, decision },
  });
}

export function publishReportTemplate(templateId: string, version: number): Promise<ReportTemplate> {
  return request<ReportTemplate>(`${urlOf(templateId)}/publish`, { method: "POST", body: { version } });
}

/** The template new reports start in: an uploaded one that is published, or Standard where null. */
export function makeDefaultTemplate(templateId: string | null): Promise<void> {
  return request<void>(`${TEMPLATES}/default`, { method: "PUT", body: { templateId } });
}

export function deleteReportTemplate(templateId: string): Promise<void> {
  return request<void>(urlOf(templateId), { method: "DELETE" });
}

export function downloadTaggedTemplate(templateId: string): Promise<Blob> {
  return requestBlob(`${urlOf(templateId)}/tagged`);
}

export function previewReportTemplate(templateId: string, format: ReportPreviewFormat): Promise<Blob> {
  return requestBlob(`${urlOf(templateId)}/preview?format=${format}`, { method: "POST" });
}
