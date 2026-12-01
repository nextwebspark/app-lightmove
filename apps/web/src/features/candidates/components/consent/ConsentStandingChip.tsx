import { cn } from "../../../../lib/cn";
import type { ConsentStandingTone } from "../../api/types";
import { STANDING_CLASSES, STANDING_LABELS } from "../../lib/consentStanding";

/** A person's consent colour (#1475), as the drawer and the Candidates column draw it. */
export function ConsentStandingChip({ tone, className }: { tone: ConsentStandingTone; className?: string }) {
  return (
    <span
      className={cn(
        "type-tag inline-flex items-center gap-1.5 rounded-full px-2 py-0.5",
        STANDING_CLASSES[tone],
        className,
      )}
    >
      <span aria-hidden="true" className="size-1.5 rounded-full bg-current" />
      {STANDING_LABELS[tone]}
    </span>
  );
}
