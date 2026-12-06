import { useState } from "react";
import { Button, Input } from "../../../components/ui";
import { useRadioGroupKeys } from "../../../components/ui/useRadioGroupKeys";
import { cn } from "../../../lib/cn";
import type { TemplateRating } from "../api/types";
import { bandsAreValid, equalBandsOf, levelsAreValid, LONGEST_LEVEL, ratingLineOf } from "../lib/reportTemplates";
import { TemplatePill } from "./TemplatePills";
import { confidentialReportsWording } from "../wording";

type RowsMode = "examples" | "fixed";

/**
 * The template's rating scale, read once at upload: each level's name, the score out of 10 it starts at, and whether
 * its rows are examples replaced by the position's competencies or a framework kept as it is. The AI never sets a
 * rating.
 */
export function TemplateRatingBlock({
  rating,
  pending,
  onSave,
}: {
  rating: TemplateRating;
  pending: boolean;
  onSave: (levels: string[], bands: number[], examples: boolean) => void;
}) {
  const [levelDrafts, setLevelDrafts] = useState<string[]>(rating.levels);
  const [bandDrafts, setBandDrafts] = useState<string[]>(rating.bands.map(String));
  const [mode, setMode] = useState<RowsMode>(rating.examples ? "examples" : "fixed");
  const bands = bandDrafts.map((draft) => Number(draft.replace(",", ".")));
  const levelNames = levelDrafts.map((draft) => draft.trim());
  const valid = bandDrafts.every((draft) => draft.trim() !== "") && bandsAreValid(bands);
  const namesValid = levelsAreValid(levelNames, rating.style);
  const changed =
    bands.some((band, index) => band !== rating.bands[index]) ||
    levelNames.some((name, index) => name !== rating.levels[index]) ||
    (mode === "examples") !== rating.examples;
  const modeKeys = useRadioGroupKeys<RowsMode>(["examples", "fixed"], mode, setMode);
  const levels = rating.levels.length;

  return (
    <div
      className={cn(
        "rounded-u-control border px-3 py-3",
        rating.flagged ? "border-u-inferred/45 bg-u-inferred-tint" : "border-u-border bg-u-surface",
      )}
    >
      <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
        <span className="type-heading text-u-text">Template scale</span>
        <span className="text-body text-u-text2">
          {levelNames[0] || "1"} <span className="text-u-text3">· · ·</span> {levelNames[levels - 1] || levels}
        </span>
        <span className="text-note text-u-text3">{ratingLineOf(rating)}</span>
      </div>

      <div role="table" aria-label="Score bands" className="mt-3 flex flex-col gap-1">
        <div role="row" className="grid grid-cols-[minmax(0,1fr)_minmax(0,1fr)] gap-3 type-summary-label text-u-text3">
          <span role="columnheader">Level</span>
          <span role="columnheader">{confidentialReportsWording.text("templateRatingBlock.scoreOutOf")}</span>
        </div>
        {rating.levels.map((_, index) => {
          const from = index === 0 ? "0" : (bandDrafts[index - 1] ?? "");
          const last = index === levels - 1;
          return (
            <div key={index} role="row" className="grid grid-cols-[minmax(0,1fr)_minmax(0,1fr)] items-center gap-3">
              <span role="cell" className="flex items-center gap-2 text-body text-u-text">
                {index + 1}
                <Input
                  aria-label={`Level ${index + 1} name`}
                  value={levelDrafts[index] ?? ""}
                  maxLength={LONGEST_LEVEL}
                  invalid={!namesValid}
                  placeholder="Name it"
                  onChange={(event) =>
                    setLevelDrafts((drafts) => drafts.map((draft, at) => (at === index ? event.target.value : draft)))
                  }
                  className="min-w-0 flex-1 px-1.5 py-1 text-note"
                />
              </span>
              <span role="cell" className="flex items-center gap-1.5 font-mono text-note text-u-text2">
                {from} –
                {last ? (
                  <span>10</span>
                ) : (
                  <Input
                    inputMode="decimal"
                    aria-label={`Level ${index + 1} ends at`}
                    value={bandDrafts[index]}
                    invalid={!valid}
                    onChange={(event) =>
                      setBandDrafts((drafts) => drafts.map((draft, at) => (at === index ? event.target.value : draft)))
                    }
                    className="w-[46px] px-1.5 py-1 text-center text-note"
                  />
                )}
              </span>
            </div>
          );
        })}
      </div>
      <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-note text-u-text3">
        {!valid && (
          <span role="alert" className="text-u-offlimits">
            {confidentialReportsWording.text("templateRatingBlock.eachBandMustEndAbove")}
          </span>
        )}
        {!namesValid && (
          <span role="alert" className="text-u-offlimits">
            {rating.style === "word"
              ? confidentialReportsWording.text("templateRatingBlock.nameEachLevelAReport")
              : confidentialReportsWording.text("templateRatingBlock.nameTheLevelsAsThe")}
          </span>
        )}
        <span>{confidentialReportsWording.text("templateRatingBlock.aScoreOnABoundary")}</span>
        <button
          type="button"
          className="font-medium text-u-accent hover:underline"
          onClick={() => setBandDrafts(equalBandsOf(levels).map(String))}
        >
          Equal bands
        </button>
      </div>

      <div className="mt-4">
        <div className="type-micro-label font-mono text-u-text3">The template's rows</div>
        {rating.rows.length > 0 && (
          <div className="mt-1.5 flex flex-wrap gap-1.5">
            {rating.rows.map((row, index) => (
              <TemplatePill key={`${row}-${index}`} tone="neutral">
                {row || `Row ${index + 1}`}
              </TemplatePill>
            ))}
          </div>
        )}
        <div role="radiogroup" aria-label="The template's rows" className="mt-2 flex flex-col" {...modeKeys}>
          <RowsOption
            mode="examples"
            chosen={mode}
            onPick={setMode}
            title="Example rows: replaced by the position's competencies"
            line={confidentialReportsWording.text("templateRatingBlock.eachReportListsTheCompetencies")}
          />
          <RowsOption
            mode="fixed"
            chosen={mode}
            onPick={setMode}
            title="A fixed list: keep these rows"
            line={confidentialReportsWording.text("templateRatingBlock.eachRowTakesTheScore")}
          />
        </div>
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-2">
        {rating.flagged && (
          <>
            <TemplatePill tone="inferred">AI unsure · confirm scale</TemplatePill>
            <span className="min-w-0 flex-1 text-note text-u-text2">
              {confidentialReportsWording.text("templateRatingBlock.checkTheLevelsNamesAnd")}
            </span>
          </>
        )}
        {rating.confirmed && !rating.flagged && !changed && (
          <span className="flex-1 text-note font-medium text-u-direct">✓ Confirmed</span>
        )}
        {(rating.flagged || changed) && (
          <Button
            size="xs"
            variant={rating.flagged ? "secondary" : "primary"}
            disabled={pending || !valid || !namesValid}
            onClick={() => onSave(levelNames, bands, mode === "examples")}
            className="ms-auto"
          >
            {rating.flagged ? "Confirm" : "Save scale"}
          </Button>
        )}
      </div>
      <p className="mt-2 text-note text-u-text3">
        {confidentialReportsWording.text("templateRatingBlock.aCompetencyWithNoScore")}
      </p>
    </div>
  );
}

function RowsOption({
  mode,
  chosen,
  onPick,
  title,
  line,
}: {
  mode: RowsMode;
  chosen: RowsMode;
  onPick: (mode: RowsMode) => void;
  title: string;
  line: string;
}) {
  const on = mode === chosen;
  return (
    <button
      type="button"
      role="radio"
      aria-checked={on}
      tabIndex={on ? 0 : -1}
      onClick={() => onPick(mode)}
      className="flex w-full items-start gap-2.5 py-1.5 text-start"
    >
      <span
        aria-hidden="true"
        className={cn(
          "mt-[3px] size-3 flex-none rounded-full bg-u-raised",
          on ? "border-4 border-u-accent" : "border border-u-border-strong",
        )}
      />
      <span className="min-w-0">
        <span className="block text-body text-u-text">{title}</span>
        <span className="block text-note text-u-text3">{line}</span>
      </span>
    </button>
  );
}
