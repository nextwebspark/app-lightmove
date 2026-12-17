import { formatInstantDate } from "../../../lib/format";
import type { ConfidentialReport, ReportTemplateSummary, StartConfidentialReportPayload } from "../api/types";
import { confidentialReportsWording } from "../wording";

/** Standard, or an uploaded template's id. */
export type TemplateKey = string;

export const STANDARD_KEY: TemplateKey = "standard";

/** A template the create dialog offers: Standard first, then each uploaded one, those not yet published held back. */
export interface TemplateOption {
  key: TemplateKey;
  name: string;
  meta: string;
  ready: boolean;
  isDefault: boolean;
}

/** Which template the dialog opens on: the one asked for, or the default unless that is the one to move away from. */
export interface TemplateChoice {
  prefer?: TemplateKey | null;
  avoid?: TemplateKey | null;
}

export function templateOptionsOf(templates: readonly ReportTemplateSummary[]): TemplateOption[] {
  const uploaded = templates.map((template) => {
    const ready = template.status === "ready";
    return {
      key: template.id,
      name: template.name,
      meta: ready
        ? [template.fileName, `uploaded ${formatInstantDate(template.createdAt)}`].filter(Boolean).join(" · ")
        : confidentialReportsWording.text("templatePicker.notReadyYetAnAdmin"),
      ready,
      isDefault: ready && template.isDefault,
    };
  });
  const standard: TemplateOption = {
    key: STANDARD_KEY,
    name: "Standard",
    meta: confidentialReportsWording.text("templatePicker.builtInBrandedWithYour"),
    ready: true,
    isDefault: !uploaded.some((option) => option.isDefault),
  };
  return [standard, ...uploaded];
}

export function initialTemplateOf(options: readonly TemplateOption[], choice: TemplateChoice | undefined): TemplateKey {
  const ready = options.filter((option) => option.ready);
  if (choice?.prefer && ready.some((option) => option.key === choice.prefer)) return choice.prefer;
  const fallback = ready.find((option) => option.isDefault) ?? ready[0];
  if (choice?.avoid && fallback?.key === choice.avoid) {
    return ready.find((option) => option.key !== choice.avoid)?.key ?? fallback.key;
  }
  return fallback?.key ?? STANDARD_KEY;
}

/** The template a report is in, as the dialog names it; null for an uploaded one deleted since. */
export function templateKeyOf(report: ConfidentialReport): TemplateKey | null {
  if (report.template === "uploaded") return report.templateId;
  return report.template === "standard" ? STANDARD_KEY : null;
}

export function startPayloadOf(key: TemplateKey, cvVersionId: string | null): StartConfidentialReportPayload {
  return key === STANDARD_KEY ? { template: "standard", cvVersionId } : { templateId: key, cvVersionId };
}
