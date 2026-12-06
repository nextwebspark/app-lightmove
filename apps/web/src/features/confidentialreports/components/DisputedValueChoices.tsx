import type { DraftField } from "../api/types";
import { chipOf } from "../lib/reportDraft";
import { SourceChip } from "./SourceChip";
import { confidentialReportsWording } from "../wording";

/** The values two sources disagree on, as radio cards; a pick settles the value and the input takes their place. */
export function DisputedValueChoices({
  id,
  field,
  label,
  onPick,
}: {
  /** The row label's `htmlFor`, so it names something while the choices stand in for the input. */
  id: string;
  field: DraftField;
  label: string;
  onPick: (index: number) => void;
}) {
  return (
    <div id={id} role="radiogroup" aria-label={`${label}: the sources disagree`} className="grid gap-1.5">
      <span className="text-meta text-u-text3">
        {confidentialReportsWording.text("disputedValueChoices.theSourcesDisagreePickThe")}
      </span>
      {field.alternatives.map((choice, index) => (
        <button
          key={`${choice.source}-${index}`}
          type="button"
          role="radio"
          aria-checked="false"
          onClick={() => onPick(index)}
          className="flex w-full items-start gap-2.5 rounded-lg border border-u-border bg-u-raised px-3 py-2.5 text-start hover:border-u-accent"
        >
          <SourceChip look={chipOf(choice.source, choice.from, "set")} />
          <span className="min-w-0 flex-1">
            <span className="block text-note font-semibold text-u-text">{choice.value}</span>
            {choice.quote && <span className="mt-0.5 block text-meta italic text-u-text3">“{choice.quote}”</span>}
          </span>
        </button>
      ))}
    </div>
  );
}
