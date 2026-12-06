import type { ReactNode } from "react";
import { cn } from "../../../../lib/cn";
import type { WordingPillTone } from "../lib/wordingLabels";

const TONE_CLASS: Record<WordingPillTone, string> = {
  plain: "border border-u-border-strong text-u-text3",
  edited: "bg-u-inferred-tint text-u-inferred",
  draft: "bg-u-signal-tint text-u-signal",
  changed: "bg-u-accent-tint text-u-accent",
  danger: "bg-u-offlimits-tint text-u-offlimits",
};

export function WordingPill({ tone, children }: { tone: WordingPillTone; children: ReactNode }) {
  return <span className={cn("flex-none whitespace-nowrap rounded-full px-2 py-0.5 type-tag", TONE_CLASS[tone])}>{children}</span>;
}
