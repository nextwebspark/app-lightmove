import type { CSSProperties } from "react";
import { cn } from "../../../../lib/cn";
import type { ConsentMarkKind } from "../../lib/consentChoice";

const DIRECT = "var(--color-u-direct)";
const OFFLIMITS = "var(--color-u-offlimits)";
const SURFACE = "var(--color-u-surface)";

function markStyleOf(kind: ConsentMarkKind, onChip: boolean): CSSProperties {
  switch (kind) {
    case "all":
      return { background: onChip ? "currentColor" : DIRECT };
    case "role":
      return { border: `1.5px solid ${DIRECT}`, background: `linear-gradient(90deg, transparent 50%, ${DIRECT} 50%)` };
    case "declined":
      return {
        background: `linear-gradient(135deg, ${OFFLIMITS} 41%, ${SURFACE} 41%, ${SURFACE} 59%, ${OFFLIMITS} 59%)`,
      };
    case "none":
      return { border: "1.5px solid var(--color-u-text3)" };
  }
}

/**
 * One of the four consent marks: filled for a yes to all roles, half for named roles, a ring for none, struck red for
 * a no. On a chip the all-roles mark takes the chip's own colour, since the chip is already green.
 */
export function ConsentMark({
  kind,
  size = 10,
  onChip = false,
  className,
}: {
  kind: ConsentMarkKind;
  size?: number;
  onChip?: boolean;
  className?: string;
}) {
  return (
    <span
      aria-hidden
      data-mark={kind}
      className={cn("inline-block flex-none rounded-full", className)}
      style={{ width: size, height: size, boxSizing: "border-box", ...markStyleOf(kind, onChip) }}
    />
  );
}
