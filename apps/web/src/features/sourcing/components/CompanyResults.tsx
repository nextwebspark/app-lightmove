import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Skeleton } from "../../../components/ui/Skeleton";
import { cn } from "../../../lib/cn";
import type { CompanyCount, CompanyProgress, CompanySuggestions, SuggestedPerson } from "../api/sourcingApi";
import { stepLineOf } from "../lib/searchProgress";
import { titleLevelOf } from "../lib/suggestionReasons";
import { SuggestionRow } from "./SuggestionRow";
import { sourcingWording } from "../wording";

/** Where a company stands in the search on screen. */
export type CompanyStatus =
  | "searching"
  | "waiting"
  | "loading"
  | "searched"
  | "unsearched"
  | "noPage"
  | "failed"
  | "stopped";

const STATUS_NOTE: Partial<Record<CompanyStatus, string>> = {
  waiting: "Next in line",
  unsearched: "Not searched yet",
  noPage: "No LinkedIn page — add it with Edit company to search here",
  failed: "The search failed here — search again",
  stopped: "Not searched — the search was stopped",
};

/**
 * One company's results: the people who fit, best first, then — folded — those with no title on record and those
 * who don't fit, each still tickable. A company where nobody fits offers words to try and a search of it alone.
 */
export function CompanyResults({
  companyName,
  status,
  step,
  count,
  leftOut = false,
  found,
  levelTab,
  isTicked,
  onToggle,
  onOpen,
  openSlug,
  countryName,
  tryWords,
  onTryWord,
  onSearchAgain,
}: {
  companyName: string;
  status: CompanyStatus;
  /** The step a company being searched has reached. */
  step?: CompanyProgress;
  /** What a search would reach here, counted free, shown before the company is searched. */
  count?: CompanyCount;
  /** Unticked in the search's Companies, so the next search passes it by. */
  leftOut?: boolean;
  found: CompanySuggestions | null;
  levelTab: string | null;
  isTicked: (person: SuggestedPerson) => boolean;
  onToggle: (person: SuggestedPerson) => void;
  onOpen: (person: SuggestedPerson) => void;
  openSlug: string | null;
  countryName: (code: string) => string;
  tryWords: { word: string; count: number }[];
  onTryWord: (word: string) => void;
  onSearchAgain: () => void;
}) {
  const [howOpen, setHowOpen] = useState(false);
  const [noTitleOpen, setNoTitleOpen] = useState(false);
  const [notFitOpen, setNotFitOpen] = useState(false);
  const people = found?.people ?? [];
  const inTab = (person: SuggestedPerson) => levelTab === null || titleLevelOf(person) === levelTab;
  const fits = people.filter((person) => person.verdict === "FITS" && inTab(person));
  const noTitle = levelTab === null ? people.filter((person) => person.verdict === "NO_TITLE") : [];
  const notFit = levelTab === null ? people.filter((person) => person.verdict === "NOT_FIT") : [];
  const result = found?.result ?? null;
  const onPosition = people.filter((person) => person.candidateId !== null).length;
  const nobodyFits = status === "searched" && result !== null && result.fits === 0;
  if (levelTab !== null && status === "searched" && fits.length === 0) return null;

  const row = (person: SuggestedPerson) => (
    <SuggestionRow
      key={person.linkedinSlug}
      person={person}
      ticked={isTicked(person)}
      onToggle={() => onToggle(person)}
      onOpen={() => onOpen(person)}
      highlighted={openSlug === person.linkedinSlug}
      countryName={countryName}
    />
  );

  return (
    <section
      aria-label={companyName}
      className={cn("mx-[18px] mt-3.5 overflow-hidden rounded-lg border border-u-border", leftOut && "opacity-70")}
    >
      <div className="flex flex-wrap items-center gap-2.5 bg-u-sunken px-3 py-2.5">
        <span className="text-body font-semibold text-u-text">{companyName}</span>
        {count && status === "unsearched" && (
          <span className="font-mono text-note text-u-text3">
            {sourcingWording.text("companyResults.matchToBuyAlreadyOn", {
              match: count.match,
              toBuy: count.toBuy,
              onFile: count.onFile,
            })}
          </span>
        )}
        {leftOut && <span className="text-note font-medium text-u-text3">
          {sourcingWording.text("companyResults.leftOutOfThisSearch")}
        </span>}
        {result && status === "searched" && (
          <span className="font-mono text-note text-u-text3">
            {result.found} found · {result.fits} fit{onPosition > 0 ? ` · ${onPosition} on this position` : ""}
          </span>
        )}
        {status === "searching" && (
          <span className="inline-flex items-center gap-1.5 text-note font-medium text-u-text2">
            <span className="size-[11px] animate-spin rounded-full border-2 border-u-border border-t-u-accent" />
            {stepLineOf(step)}
          </span>
        )}
        {STATUS_NOTE[status] && !(leftOut && status === "unsearched") && <span className="text-note font-medium text-u-text3">{STATUS_NOTE[status]}</span>}
        {nobodyFits && result.found === 0 && (
          <span className="rounded-full bg-u-signal-tint px-2.5 py-0.5 text-meta font-semibold text-u-signal">
            Nobody found
          </span>
        )}
        {found?.expired && <span className="text-note font-medium text-u-text3">
          {sourcingWording.text("companyResults.resultsExpiredSearchAgain")}
        </span>}
        <span className="flex-1" />
        {result && status === "searched" && (
          <button
            type="button"
            aria-expanded={howOpen}
            onClick={() => setHowOpen(!howOpen)}
            className="inline-flex items-center gap-1 text-note font-medium text-u-text3 hover:text-u-text"
          >
            How we searched
            <Icon d={howOpen ? ICONS.chevronDown : ICONS.chevronRight} size={12} />
          </button>
        )}
      </div>
      {howOpen && result && (
        <div className="flex flex-col gap-1 border-t border-u-border py-2.5 pl-12 pr-3 font-mono text-note text-u-text2">
          <span>
            {sourcingWording.text("companyResults.liveProfilesMatchBought", {
              matched: result.matched ?? 0,
              bought: result.bought,
              cached: result.cached,
            })}
          </span>
          <span>
            {sourcingWording.text("companyResults.profileIndexHereMentionThe", {
              indexFound: result.indexFound,
              titleChecks: result.titleChecks,
            })}
          </span>
        </div>
      )}
      {(status === "searching" || status === "loading") && <PeopleSkeleton />}
      {fits.map(row)}
      {nobodyFits && (
        <div className="border-t border-u-border py-3 pl-12 pr-3">
          <p className="text-note text-u-text2">
            {result.found === 0
              ? sourcingWording.text("companyResults.nobodyHereHasTheseTitle")
              : sourcingWording.text("companyResults.somebodyWasFoundButNobody")}
          </p>
          <div className="mt-2 flex flex-wrap items-center gap-1.5">
            {tryWords.length > 0 && <span className="text-note font-medium text-u-text3">Try</span>}
            {tryWords.map(({ word, count }) => (
              <button
                key={word}
                type="button"
                onClick={() => onTryWord(word)}
                className="inline-flex items-center gap-1.5 rounded-full border border-dashed border-u-border-strong px-2.5 py-[3px] text-note font-medium hover:bg-u-raised"
              >
                <Icon d={ICONS.plus} size={11} />
                {word}
                <span className="text-meta font-semibold tabular-nums text-u-text3">{count}</span>
              </button>
            ))}
            <span className="flex-1" />
            <button
              type="button"
              onClick={onSearchAgain}
              className="h-7 rounded-md border border-u-border-strong px-2.5 text-note font-medium hover:bg-u-raised"
            >
              Search this company again
            </button>
          </div>
        </div>
      )}
      {(noTitle.length > 0 || notFit.length > 0) && (
        <div className="flex gap-[18px] border-t border-u-border py-2 pl-12 pr-3">
          {noTitle.length > 0 && (
            <Fold label={`Title not on record (${noTitle.length})`} open={noTitleOpen} onToggle={setNoTitleOpen} />
          )}
          {notFit.length > 0 && (
            <Fold label={`Doesn't fit the role (${notFit.length})`} open={notFitOpen} onToggle={setNotFitOpen} />
          )}
        </div>
      )}
      {noTitleOpen && noTitle.map(row)}
      {notFitOpen && notFit.map(row)}
    </section>
  );
}

/** A company's frame before its name is known — the same block the company will be, so nothing moves when it lands. */
export function CompanyPlaceholder() {
  return (
    <div aria-hidden="true" className="mx-[18px] mt-3.5 overflow-hidden rounded-lg border border-u-border">
      <div className="flex items-center gap-2.5 bg-u-sunken px-3 py-3">
        <Skeleton className="h-3.5 w-44" />
      </div>
    </div>
  );
}

/** Rows standing in for people while a company is searched, or its results are read back. */
export function PeopleSkeleton({ rows = 3 }: { rows?: number }) {
  return (
    <div aria-hidden="true">
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="flex items-center gap-3 border-t border-u-border py-3 pl-3 pr-3">
          <Skeleton className="size-4 flex-none" />
          <Skeleton className="size-8 flex-none rounded-full" />
          <div className="flex min-w-0 flex-1 flex-col gap-1.5">
            <Skeleton className={cn("h-3.5", index % 2 === 0 ? "w-48" : "w-40")} />
            <Skeleton className={cn("h-3", index % 2 === 0 ? "w-72" : "w-56")} />
          </div>
          <Skeleton className="h-5 w-14 flex-none rounded-full" />
        </div>
      ))}
    </div>
  );
}

function Fold({ label, open, onToggle }: { label: string; open: boolean; onToggle: (open: boolean) => void }) {
  return (
    <button
      type="button"
      aria-expanded={open}
      onClick={() => onToggle(!open)}
      className={cn("inline-flex items-center gap-1 text-note font-medium", open ? "text-u-text" : "text-u-text2")}
    >
      <Icon d={open ? ICONS.chevronDown : ICONS.chevronRight} size={12} className="text-u-text3" />
      {label}
    </button>
  );
}
