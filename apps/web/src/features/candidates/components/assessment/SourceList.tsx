import { formatInstantDate } from "../../../../lib/format";
import type { EvidenceSource } from "../../api/scorecardTypes";

/** What an AI draft rests on, one chip a source: "Note · Yara Haddad · 16 Sep 2026". */
export function SourceList({ sources }: { sources: readonly EvidenceSource[] }) {
  if (sources.length === 0) return null;
  return (
    <div className="flex flex-wrap items-center gap-x-1.5 gap-y-1">
      <span aria-hidden="true" className="text-eyebrow text-u-text3">
        Sources
      </span>
      <ul aria-label="Sources" className="contents">
        {sources.map((source, index) => (
          <li
            key={`${source.kind}-${source.refId ?? index}-${source.label}`}
            className="rounded-sm border border-u-border bg-u-raised px-1.5 py-px text-eyebrow whitespace-nowrap text-u-text2"
          >
            {chipOf(source)}
          </li>
        ))}
      </ul>
    </div>
  );
}

function chipOf(source: EvidenceSource): string {
  const day = source.at ? formatInstantDate(source.at) : null;
  return day ? `${source.label} · ${day}` : source.label;
}
