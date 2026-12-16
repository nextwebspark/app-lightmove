import { Button } from "../../../components/ui";
import { useRadioGroupKeys } from "../../../components/ui/useRadioGroupKeys";
import { cn } from "../../../lib/cn";
import type { TemplateRepeat } from "../api/types";
import { repeatLineOf } from "../lib/reportTemplates";
import { TemplatePill } from "./TemplatePills";
import { confidentialReportsWording } from "../wording";

type ExamplesMode = "remove" | "keep";

/**
 * A block the template repeats once per item: whether the further examples it shows after the first stay in each
 * report, and a word from the admin where the reading was unsure of it. One with nothing filled inside cannot be
 * confirmed: only reading the template again fills it.
 */
export function TemplateRepeatBlock({
  repeat,
  pending,
  onChange,
}: {
  repeat: TemplateRepeat;
  pending: boolean;
  onChange: (keepExamples: boolean) => void;
}) {
  const mode: ExamplesMode = repeat.keepExamples ? "keep" : "remove";
  const pick = (next: ExamplesMode) => {
    if (next !== mode) onChange(next === "keep");
  };
  const keys = useRadioGroupKeys<ExamplesMode>(["remove", "keep"], mode, pick);
  const line = repeatLineOf(repeat);

  return (
    <div
      data-testid={`repeat-${repeat.id}`}
      className={cn(
        "rounded-u-control border px-3 py-3",
        repeat.flagged ? "border-u-inferred/45 bg-u-inferred-tint" : "border-u-border bg-u-surface",
      )}
    >
      <div className="text-body text-u-text">↻ {repeat.fieldLabel}</div>
      {line && <p className="mt-1 text-note text-u-text2">{line}</p>}
      {repeat.filled && repeat.examples > 0 && (
        <div
          role="radiogroup"
          aria-label={`The examples after the first in ${repeat.fieldLabel}`}
          className="mt-2 flex flex-wrap gap-2"
          {...keys}
        >
          <ExamplesOption mode="remove" chosen={mode} disabled={pending} onPick={pick} title="Take them out" />
          <ExamplesOption mode="keep" chosen={mode} disabled={pending} onPick={pick} title="Keep them in each report" />
        </div>
      )}
      {repeat.flagged && repeat.filled && (
        <div className="mt-2.5 flex flex-wrap items-center gap-2">
          <TemplatePill tone="inferred">AI unsure · confirm</TemplatePill>
          <span className="min-w-0 flex-1 text-note text-u-text2">
            {confidentialReportsWording.text("templateRepeatBlock.checkInThePreviewThat")}
          </span>
          <Button size="xs" variant="secondary" disabled={pending} onClick={() => onChange(repeat.keepExamples)}>
            Confirm
          </Button>
        </div>
      )}
      {repeat.confirmed && !repeat.flagged && (
        <div className="mt-2 text-note font-medium text-u-direct">✓ Confirmed</div>
      )}
    </div>
  );
}

function ExamplesOption({
  mode,
  chosen,
  disabled,
  onPick,
  title,
}: {
  mode: ExamplesMode;
  chosen: ExamplesMode;
  disabled: boolean;
  onPick: (mode: ExamplesMode) => void;
  title: string;
}) {
  const on = mode === chosen;
  return (
    <button
      type="button"
      role="radio"
      aria-checked={on}
      tabIndex={on ? 0 : -1}
      disabled={disabled}
      onClick={() => onPick(mode)}
      className={cn(
        "flex min-w-0 flex-[1_1_200px] items-center gap-2 rounded-u-control border px-3 py-2 text-start text-body text-u-text",
        on ? "border-u-accent bg-u-accent-tint" : "border-u-border bg-u-raised",
      )}
    >
      <span
        aria-hidden="true"
        className={cn(
          "size-3 flex-none rounded-full bg-u-raised",
          on ? "border-4 border-u-accent" : "border border-u-border-strong",
        )}
      />
      {title}
    </button>
  );
}
