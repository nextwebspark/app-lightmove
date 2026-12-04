import type { ReactNode } from "react";
import { cn } from "../../../lib/cn";
import type { ReportTemplateStatus } from "../api/types";

const TONES = {
  neutral: "bg-u-surface text-u-text3 ring-1 ring-u-border",
  accent: "bg-u-accent-tint text-u-accent",
  direct: "bg-u-direct-tint text-u-direct",
  signal: "bg-u-signal-tint text-u-signal",
  inferred: "bg-u-inferred-tint text-u-inferred",
  offlimits: "bg-u-offlimits-tint text-u-offlimits",
} as const;

type TemplatePillTone = keyof typeof TONES;

/** The mockups' small uppercase tag: Built in, Default, Draft, Ready, AI writes. */
export function TemplatePill({ tone, children }: { tone: TemplatePillTone; children: ReactNode }) {
  return <span className={cn("inline-block flex-none rounded-sm px-1.5 py-0.5 type-tag", TONES[tone])}>{children}</span>;
}

export function TemplateStatusPill({ status }: { status: ReportTemplateStatus }) {
  return status === "draft" ? (
    <TemplatePill tone="signal">Draft</TemplatePill>
  ) : (
    <TemplatePill tone="direct">Ready</TemplatePill>
  );
}
