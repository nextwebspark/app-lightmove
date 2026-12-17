import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import * as companiesApi from "../api/companiesApi";
import { useDebouncedValue } from "../../../lib/useComboboxList";
import { FilterCheckRow } from "../../../components/ui/FilterCheckRow";
import { TagCombobox } from "./TagCombobox";
import { strategyWording } from "../wording";

const LIST_ID = "keyword-suggestions";
/** Mirrors the server's `keywordMinQueryLength`. */
const MIN_QUERY_LENGTH = 2;

/**
 * The keyword half of the Industry panel. Only the keywords are stored — an empty list is the unticked state, so no flag
 * can disagree. Picked from the universe's vocabulary, never typed: an unknown keyword would silently narrow to nothing.
 */
export function KeywordFilter({
  selected,
  onChange,
}: {
  selected: string[];
  onChange: (keywords: string[]) => void;
}) {
  const [isIncludingKeywords, setIncludingKeywords] = useState(selected.length > 0);
  const [draft, setDraft] = useState("");
  const settled = useDebouncedValue(draft.trim());
  const isSearchable = settled.length >= MIN_QUERY_LENGTH;

  const { data } = useQuery({
    queryKey: companiesApi.KEYWORD_SEARCH_KEY(settled),
    queryFn: ({ signal }) => companiesApi.searchKeywords(settled, signal),
    enabled: isIncludingKeywords && isSearchable,
    placeholderData: keepPreviousData,
  });

  const taken = new Set(selected);
  // `settled` and not `data` alone: keepPreviousData keeps serving the last query's rows after the
  // box is cleared, so without this the list reopens itself over an empty input.
  // The server picks *which* keywords answer the query, by how much of the universe each reaches;
  // the box shows that page A to Z, so the eye can find a word in it rather than read all of it.
  const offered = isSearchable
    ? (data?.keywords ?? [])
        .filter((keyword) => !taken.has(keyword.value))
        .sort((first, second) => first.label.localeCompare(second.label))
    : [];

  const toggleIncludingKeywords = () => {
    setIncludingKeywords((on) => {
      if (on && selected.length > 0) onChange([]);
      return !on;
    });
  };

  return (
    <div className="flex flex-col gap-3">
      <FilterCheckRow
        label="Include keywords"
        checked={isIncludingKeywords}
        onToggle={toggleIncludingKeywords}
      />

      {isIncludingKeywords && (
        <>
          <TagCombobox
            listId={LIST_ID}
            noun="keywords"
            tags={selected.map((value) => ({ value, label: value }))}
            options={offered}
            emptyText={isSearchable && data !== undefined
              ? strategyWording.text("keywordFilter.noKeywordMatchesThat")
              : null}
            isStale={draft.trim() !== settled}
            onQueryChange={setDraft}
            onPick={(value) => onChange([...selected, value])}
            onRemove={(value) => onChange(selected.filter((entry) => entry !== value))}
          />
          <p className="font-sans text-[11px] leading-relaxed text-u-text3">
            {selected.length === 0
              ? strategyWording.text("keywordFilter.typeAtLeastTwoLetters")
              : strategyWording.text("keywordFilter.aCompanyCarryingAnyOne")}
          </p>
        </>
      )}
    </div>
  );
}
