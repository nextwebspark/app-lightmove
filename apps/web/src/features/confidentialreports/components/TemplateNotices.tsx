import type { ReactNode } from "react";
import { cn } from "../../../lib/cn";
import type { ReportTemplate } from "../api/types";
import {
  countOfLines,
  countOfParts,
  notUnderstoodOf,
  undecidedLeftoversOf,
  type TemplateRefusal,
} from "../lib/reportTemplates";
import { confidentialReportsWording } from "../wording";

const DOTS = {
  direct: "bg-u-direct",
  offlimits: "bg-u-offlimits",
  inferred: "bg-u-inferred",
  neutral: "bg-u-text3",
} as const;

function DotLine({ tone, children }: { tone: keyof typeof DOTS; children: ReactNode }) {
  return (
    <li className="flex items-center gap-2 text-body text-u-text2">
      <span aria-hidden="true" className={cn("size-[7px] flex-none rounded-full", DOTS[tone])} />
      {children}
    </li>
  );
}

/**
 * What reading a template found: the parts it fills, any it did not understand, the template's own lines no part
 * fills, and what is left to confirm.
 */
export function TemplateSummaryLines({
  template,
  showToConfirm,
  className,
}: {
  template: ReportTemplate;
  showToConfirm: boolean;
  className?: string;
}) {
  const notUnderstood = notUnderstoodOf(template);
  const lines = undecidedLeftoversOf(template).length;
  return (
    <ul className={cn("flex flex-wrap gap-x-4 gap-y-1.5", className)}>
      {!template.standardTags && (
        <DotLine tone="direct">
          {confidentialReportsWording.text("templateNotices.filledFromTheCvThe", {
            countOfParts: countOfParts(template.filled),
          })}
        </DotLine>
      )}
      {notUnderstood > 0 && (
        <DotLine tone="offlimits">
          {countOfParts(notUnderstood)} not understood, kept as the template has {notUnderstood === 1 ? "it" : "them"}
        </DotLine>
      )}
      {lines > 0 && (
        <DotLine tone="inferred">
          {countOfLines(lines)} left as the template has {lines === 1 ? "it" : "them"}, to keep or remove
        </DotLine>
      )}
      {template.taggedByHand && !template.standardTags && (
        <DotLine tone="neutral">{confidentialReportsWording.text("templateNotices.itsOwnTagsAreUsed")}</DotLine>
      )}
      {showToConfirm && template.unconfirmed - lines > 0 && (
        <DotLine tone="inferred">
          {confidentialReportsWording.text("templateNotices.toConfirmBeforePublishing", {
            countOfParts: countOfParts(template.unconfirmed - lines),
          })}
        </DotLine>
      )}
    </ul>
  );
}

/** A template refused, or a reading that failed: what happened, and what to do. */
export function TemplateRefusalNotice({ refusal, className }: { refusal: TemplateRefusal; className?: string }) {
  return (
    <div
      role="alert"
      className={cn("rounded-u-control border border-u-offlimits/40 bg-u-offlimits-tint px-3 py-2.5", className)}
    >
      <div className="text-body font-medium text-u-text">{refusal.title}</div>
      <div className="mt-1 text-note text-u-text2">{refusal.line}</div>
    </div>
  );
}
