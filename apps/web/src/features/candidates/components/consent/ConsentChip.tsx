import { cn } from "../../../../lib/cn";
import type { ConsentMarkKind } from "../../lib/consentChoice";
import { ConsentMark } from "./ConsentMark";

const TONES: Record<ConsentMarkKind, string> = {
  all: "border-u-direct bg-u-direct text-u-surface",
  role: "border-transparent bg-u-direct-tint text-u-direct",
  none: "border-u-border-strong bg-transparent text-u-text2",
  declined: "border-transparent bg-u-offlimits-tint text-u-offlimits",
};

/**
 * A consent answer as a pill: its mark and its words. Given `onOpen` it is the button that opens the consent popup;
 * without, a read-only label, as the grid draws it.
 */
export function ConsentChip({
  kind,
  label,
  title,
  onOpen,
  ariaLabel,
  size = "md",
  className,
}: {
  kind: ConsentMarkKind;
  label: string;
  title?: string;
  onOpen?: () => void;
  ariaLabel?: string;
  size?: "md" | "sm";
  className?: string;
}) {
  const classes = cn(
    "inline-flex max-w-full flex-none items-center gap-1.5 whitespace-nowrap rounded-full border font-mono text-meta font-semibold",
    size === "md" ? "h-7 px-2.5" : "h-5.5 px-2",
    TONES[kind],
    className,
  );
  const content = (
    <>
      <ConsentMark kind={kind} size={8} onChip />
      <span className="min-w-0 truncate">{label}</span>
    </>
  );
  if (!onOpen) {
    return (
      <span title={title} className={classes}>
        {content}
      </span>
    );
  }
  return (
    <button
      type="button"
      aria-haspopup="dialog"
      aria-label={ariaLabel ?? `Consent: ${label}. Change or see the proof`}
      title={title}
      onClick={onOpen}
      className={cn(classes, "cursor-pointer hover:brightness-105")}
    >
      {content}
    </button>
  );
}
