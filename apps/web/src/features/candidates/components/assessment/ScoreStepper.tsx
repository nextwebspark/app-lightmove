import { Icon, ICONS } from "../../../../components/layout/Icon";
import { cn } from "../../../../lib/cn";

/**
 * −, the score, +. Unscored reads "—"; the first + lands on `firstScore`, and Clear score takes it back to
 * unscored. A score still the AI's draft is drawn in the AI's tint.
 */
export function ScoreStepper({
  name,
  score,
  firstScore,
  isLocked,
  isAiDraft = false,
  onChange,
}: {
  name: string;
  score: number | null;
  firstScore: number;
  isLocked: boolean;
  isAiDraft?: boolean;
  onChange: (score: number | null) => void;
}) {
  const step = "grid h-7 w-7 place-items-center text-u-text3 hover:text-u-text disabled:opacity-35 disabled:hover:text-u-text3";
  return (
    <span className="flex w-28 flex-none justify-center">
      <span
        role="group"
        aria-label={`Score for ${name}`}
        className="flex h-7 items-center overflow-hidden rounded-u-control border border-u-border bg-u-surface"
      >
        <button
          type="button"
          aria-label={`Lower ${name}`}
          disabled={isLocked || score === null || score <= 0}
          onClick={() => score !== null && onChange(score - 1)}
          className={step}
        >
          <Icon d="M5 12h14" size={12} />
        </button>
        <output
          aria-live="polite"
          aria-label={`${name} score`}
          className={cn(
            "grid h-full w-9 place-items-center border-x border-u-border font-mono text-note font-semibold",
            isAiDraft ? "bg-u-inferred-tint text-u-inferred" : "text-u-text",
          )}
        >
          {score ?? "—"}
        </output>
        <button
          type="button"
          aria-label={`Raise ${name}`}
          disabled={isLocked || (score !== null && score >= 10)}
          onClick={() => onChange(score === null ? firstScore : score + 1)}
          className={step}
        >
          <Icon d={ICONS.plus} size={12} />
        </button>
      </span>
    </span>
  );
}
