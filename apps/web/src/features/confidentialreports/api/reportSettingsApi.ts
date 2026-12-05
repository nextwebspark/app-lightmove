import { request, requestBlob } from "../../../lib/apiClient";
import type { ReportBrandingChange, ReportPreviewBranding, ReportPreviewFormat, ReportSettings } from "./types";

/**
 * Settings → Confidential report templates: Standard's branding, its print logo, a preview on a fictional candidate,
 * and Standard as a tagged Word file to start a firm's own template from. Reads are any staff member's; every change
 * is an admin's (`REPORT_TEMPLATE_MANAGE`).
 */

export const REPORT_SETTINGS_KEY = ["report-settings"] as const;
export const PRINT_LOGO_KEY = ["report-settings", "print-logo"] as const;

const SETTINGS = "/report-settings";

export function getReportSettings(signal?: AbortSignal): Promise<ReportSettings> {
  return request<ReportSettings>(SETTINGS, { signal });
}

export function putReportSettings(change: ReportBrandingChange): Promise<ReportSettings> {
  return request<ReportSettings>(SETTINGS, { method: "PUT", body: change });
}

export function uploadPrintLogo(file: File): Promise<ReportSettings> {
  const form = new FormData();
  form.append("file", file);
  return request<ReportSettings>(`${SETTINGS}/print-logo`, {
    method: "PUT",
    body: form,
  });
}

export function removePrintLogo(): Promise<ReportSettings> {
  return request<ReportSettings>(`${SETTINGS}/print-logo`, {
    method: "DELETE",
  });
}

export function getPrintLogo(signal?: AbortSignal): Promise<Blob> {
  return requestBlob(`${SETTINGS}/print-logo`, { signal });
}

/** Standard on a fictional candidate in branding not yet saved. */
export function downloadPreview(branding: ReportPreviewBranding, format: ReportPreviewFormat): Promise<Blob> {
  return requestBlob(`${SETTINGS}/preview?format=${format}`, {
    method: "POST",
    body: branding,
  });
}

export function downloadStandardStartingPoint(): Promise<Blob> {
  return requestBlob("/report-templates/standard/starting-point");
}
