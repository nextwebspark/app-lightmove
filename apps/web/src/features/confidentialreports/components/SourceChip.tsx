import { Icon, ICONS } from "../../../components/layout/Icon";
import { cn } from "../../../lib/cn";
import type { ChipTone, SourceChipLook } from "../lib/reportDraft";

const TONES: Record<ChipTone, string> = {
  neutral: "bg-u-raised text-u-text2",
  cv: "bg-u-adjacent-tint text-u-adjacent",
  inferred: "bg-u-inferred-tint text-u-inferred",
  call: "bg-u-direct-tint text-u-direct",
  you: "bg-u-accent-tint text-u-accent",
  signal: "bg-u-signal-tint text-u-signal",
};

/** Where a report's value came from, or what it waits on (`PositionConfidentialReport.dc.html`'s chips). */
export function SourceChip({ look, className }: { look: SourceChipLook; className?: string }) {
  return (
    <span
      className={cn(
        "inline-flex flex-none items-center gap-1 whitespace-nowrap rounded-sm px-[7px] py-0.5 font-mono text-eyebrow font-semibold",
        TONES[look.tone],
        className,
      )}
    >
      {look.ai && <Icon d={ICONS.sparkle} size={10} />}
      {look.label}
    </span>
  );
}
