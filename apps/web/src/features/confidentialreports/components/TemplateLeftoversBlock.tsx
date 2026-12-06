import { Button } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import type { TemplateLeftover, TemplateLeftoverDecision } from "../api/types";
import { countOfLines } from "../lib/reportTemplates";
import { TemplatePill } from "./TemplatePills";
import { confidentialReportsWording } from "../wording";

/**
 * Lines no part fills that read like the template's own examples: a sample name, "xxx", a consultant's contact. Each
 * report prints a kept line word for word, so Publish waits until each is kept or removed.
 */
export function TemplateLeftoversBlock({
  leftovers,
  pending,
  onDecide,
}: {
  leftovers: TemplateLeftover[];
  pending: boolean;
  onDecide: (paragraphs: string[], decision: TemplateLeftoverDecision) => void;
}) {
  const undecided = leftovers.filter((leftover) => leftover.decision === null);

  return (
    <section aria-label="Left as the template has it" className="rounded-u-card border border-u-border bg-u-raised p-4">
      <div className="flex flex-wrap items-center gap-2">
        <span className="type-heading text-u-text">
          {confidentialReportsWording.text("templateLeftoversBlock.leftAsTheTemplateHas")}
        </span>
        {undecided.length > 0 && (
          <TemplatePill tone="inferred">{countOfLines(undecided.length)} to decide</TemplatePill>
        )}
        {undecided.length > 1 && (
          <Button
            size="xs"
            variant="secondary"
            disabled={pending}
            onClick={() => onDecide(undecided.map((leftover) => leftover.paragraph), "remove")}
            className="ms-auto"
          >
            Remove all {undecided.length}
          </Button>
        )}
      </div>
      <p className="mt-1 text-note text-u-text3">
        {confidentialReportsWording.text("templateLeftoversBlock.noPartFillsTheseLines")}
      </p>
      <ul className="mt-3 flex flex-col gap-1.5">
        {leftovers.map((leftover) => (
          <li
            key={leftover.paragraph}
            data-testid={`leftover-${leftover.paragraph}`}
            className={cn(
              "flex flex-wrap items-center gap-x-3 gap-y-2 rounded-u-control border px-3 py-2",
              leftover.decision === null ? "border-u-inferred/45 bg-u-inferred-tint" : "border-u-border bg-u-surface",
            )}
          >
            <div className="min-w-0 flex-[1_1_260px]">
              <div className="break-words font-mono text-note text-u-text">{leftover.text}</div>
              <div className="mt-0.5 text-meta text-u-text3">
                {leftover.section}
                {leftover.reason === "contact" && " · held an email or phone"}
              </div>
            </div>
            <div role="group" aria-label={`“${leftover.text}”`} className="flex flex-none gap-1.5">
              <DecisionButton
                decision="keep"
                leftover={leftover}
                pending={pending}
                onDecide={onDecide}
                label="Keep"
              />
              <DecisionButton
                decision="remove"
                leftover={leftover}
                pending={pending}
                onDecide={onDecide}
                label="Remove"
              />
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}

function DecisionButton({
  decision,
  leftover,
  pending,
  onDecide,
  label,
}: {
  decision: TemplateLeftoverDecision;
  leftover: TemplateLeftover;
  pending: boolean;
  onDecide: (paragraphs: string[], decision: TemplateLeftoverDecision) => void;
  label: string;
}) {
  const on = leftover.decision === decision;
  return (
    <Button
      size="xs"
      variant={on ? "primary" : "secondary"}
      aria-pressed={on}
      disabled={pending}
      onClick={() => {
        if (!on) onDecide([leftover.paragraph], decision);
      }}
    >
      {label}
    </Button>
  );
}
