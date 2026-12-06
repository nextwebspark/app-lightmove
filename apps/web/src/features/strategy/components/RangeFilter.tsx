import { useId } from "react";
import type { FacetCount, NumericRange } from "../api/types";
import { cn } from "../../../lib/cn";
import { FacetsUnavailable } from "./FacetsUnavailable";
import { FilterCheckRow } from "../../../components/ui/FilterCheckRow";
import { isInverted } from "../lib/filterRanges";
import { strategyWording } from "../wording";

/**
 * The Employees and Revenue panels. The mode is derived, never stored (a non-null `range` is Custom), and switching
 * clears the side left, so panel and query never disagree.
 */
export function RangeFilter({
  options,
  unavailable = false,
  selectedBands,
  range,
  onToggleBand,
  onRangeChange,
  minPlaceholder = "Min",
  maxPlaceholder = "Max",
  footnote,
}: {
  options: FacetCount[] | undefined;
  /** The counts were refused, not merely unread — a skeleton here would pulse forever. */
  unavailable?: boolean;
  selectedBands: string[];
  range: NumericRange | null;
  onToggleBand: (value: string) => void;
  onRangeChange: (range: NumericRange | null) => void;
  minPlaceholder?: string;
  maxPlaceholder?: string;
  footnote?: React.ReactNode;
}) {
  const isCustom = range !== null;
  const isRangeInverted = isInverted(range);
  const invertedMessageId = useId();

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-col gap-1">
        <ModeOption
          label="Predefined Range"
          selected={!isCustom}
          onSelect={() => onRangeChange(null)}
        />
        <ModeOption
          label="Custom Range"
          selected={isCustom}
          // Entering custom mode with both ends empty is a mode, not a constraint: the server
          // normalises an empty range away, so the table keeps showing the full scope until a
          // figure is typed.
          onSelect={() => onRangeChange({ min: null, max: null })}
        />
      </div>

      {isCustom ? (
        <div className="flex flex-col gap-1.5">
          <div className="flex items-center gap-2">
            <BoundInput
              placeholder={minPlaceholder}
              value={range.min}
              describedBy={isRangeInverted ? invertedMessageId : undefined}
              onChange={(min) => onRangeChange({ ...range, min })}
            />
            <span className="font-sans text-[12px] font-medium text-u-text3">to</span>
            <BoundInput
              placeholder={maxPlaceholder}
              value={range.max}
              describedBy={isRangeInverted ? invertedMessageId : undefined}
              onChange={(max) => onRangeChange({ ...range, max })}
            />
          </div>
          {isRangeInverted && (
            <p id={invertedMessageId} role="alert" className="font-sans text-meta text-u-signal">
              {strategyWording.text("rangeFilter.theMinimumIsAboveThe")}
            </p>
          )}
        </div>
      ) : (
        <div className="flex flex-col gap-[2px]">
          {unavailable && <FacetsUnavailable />}
          {!unavailable && options
            ? options.map((option) => (
                <FilterCheckRow
                  key={option.value}
                  label={option.label}
                  count={option.count}
                  checked={selectedBands.includes(option.value)}
                  onToggle={() => onToggleBand(option.value)}
                />
              ))
            : !unavailable && <RowSkeleton />}
        </div>
      )}

      {footnote}
    </div>
  );
}

function ModeOption({
  label,
  selected,
  onSelect,
}: {
  label: string;
  selected: boolean;
  onSelect: () => void;
}) {
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      onClick={onSelect}
      className={cn(
        "flex items-center gap-2 rounded-md border px-[10px] py-[6px] text-left transition",
        selected ? "border-u-accent bg-u-accent-tint" : "border-u-border-strong bg-transparent hover:border-u-text3",
      )}
    >
      <span
        className={cn(
          "grid h-[14px] w-[14px] flex-none place-items-center rounded-full shadow-[inset_0_0_0_1.5px_currentColor]",
          selected ? "text-u-accent" : "text-u-border-strong",
        )}
      >
        <span
          className={cn("h-[7px] w-[7px] rounded-full bg-u-accent", selected ? "opacity-100" : "opacity-0")}
        />
      </span>
      <span
        className={cn(
          "font-sans text-[12px] font-semibold",
          selected ? "text-u-accent" : "text-u-text",
        )}
      >
        {label}
      </span>
    </button>
  );
}

const MAX_BOUND_DIGITS = 15;

/**
 * A bound that is empty rather than zero when cleared. Parsing "" to 0 would turn "delete what I
 * typed" into "at least nothing", which reads as a constraint and is not one.
 */
function BoundInput({
  placeholder,
  value,
  describedBy,
  onChange,
}: {
  placeholder: string;
  value: number | null;
  /** The message saying why this bound is refused, which marks it invalid too. */
  describedBy: string | undefined;
  onChange: (value: number | null) => void;
}) {
  const invalid = describedBy !== undefined;
  return (
    <input
      inputMode="numeric"
      aria-label={placeholder}
      aria-invalid={invalid || undefined}
      aria-describedby={describedBy}
      placeholder={placeholder}
      value={value ?? ""}
      onChange={(event) => {
        // Capped at the digits a headcount or a revenue figure can plausibly need. Past
        // Number.MAX_SAFE_INTEGER the value the server receives is not the one that was typed, and
        // past Long.MAX_VALUE it answers with a JSON parse error rather than a validation message.
        const raw = event.target.value.replace(/[^\d]/g, "").slice(0, MAX_BOUND_DIGITS);
        onChange(raw === "" ? null : Number(raw));
      }}
      className={cn(
        "w-0 flex-1 rounded-md border border-u-border-strong bg-u-raised px-2 py-[5px] font-sans text-[12px] font-medium text-u-text outline-none focus:border-u-accent",
        invalid && "border-u-signal focus:border-u-signal",
      )}
    />
  );
}

function RowSkeleton() {
  return (
    <div className="flex flex-col gap-1">
      {[0, 1, 2, 3, 4].map((row) => (
        <div key={row} className="h-[28px] animate-pulse rounded-[5px] bg-u-raised" />
      ))}
    </div>
  );
}
