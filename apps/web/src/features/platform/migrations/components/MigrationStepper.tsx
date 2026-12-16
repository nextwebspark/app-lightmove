import { cn } from "../../../../lib/cn";
import { STEPS, type StepKey } from "../lib/migrationLabels";

/**
 * Upload → Check → Map → Dry run → Customer review → Go live. A step reached opens its view; one not reached yet, or
 * not built yet, is shown but quiet.
 */
export function MigrationStepper({
  reached,
  open,
  onOpen,
}: {
  reached: StepKey;
  open: StepKey;
  onOpen: (step: StepKey) => void;
}) {
  const reachedAt = STEPS.findIndex((step) => step.key === reached);
  return (
    <ol aria-label="Migration steps" className="my-5 flex list-none flex-wrap gap-1.5 p-0">
      {STEPS.map((step, index) => {
        const isDone = index < reachedAt;
        const isOpen = step.key === open;
        const canOpen = step.isBuilt && index <= reachedAt;
        return (
          <li key={step.key} className="flex items-center gap-1.5">
            <button
              type="button"
              disabled={!canOpen}
              aria-current={isOpen ? "step" : undefined}
              onClick={() => onOpen(step.key)}
              className={cn(
                "inline-flex items-center gap-2 rounded-full border py-1.5 pe-3 ps-1.5 text-note font-medium",
                isOpen
                  ? "border-u-accent/45 bg-u-accent-tint text-u-text"
                  : "border-u-border bg-u-surface",
                !isOpen && (isDone ? "text-u-text2" : "text-u-text3"),
                canOpen ? "cursor-pointer hover:border-u-text3" : "cursor-default",
              )}
            >
              <span
                className={cn(
                  "inline-grid size-5 place-items-center rounded-full text-eyebrow font-semibold",
                  isDone ? "bg-u-direct-tint text-u-direct" : isOpen ? "bg-u-accent text-white" : "bg-u-raised text-u-text3",
                )}
              >
                {isDone ? "✓" : index + 1}
              </span>
              {step.label}
            </button>
            {index < STEPS.length - 1 && <span aria-hidden className="text-u-text3">›</span>}
          </li>
        );
      })}
    </ol>
  );
}
