import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, Spinner } from "../../../../components/ui";
import { cn } from "../../../../lib/cn";
import { saveBlob } from "../../../../lib/saveBlob";
import type { Migration } from "../api/types";
import { countsOf, formatCount, isBeingChecked, problemLabel, problemsCsv } from "../lib/migrationLabels";

const PROBLEM_GRID =
  "grid min-w-[640px] grid-cols-[minmax(130px,1fr)_70px_minmax(110px,.8fr)_minmax(120px,.9fr)_minmax(220px,2fr)] gap-3 px-4";

/**
 * Check (`PlatformMigrations.dc.html`, `check`): the validator's report. Problems name a file, line, record and field,
 * never a value from the file.
 */
export function CheckStep({ migration, onMap }: { migration: Migration; onMap: () => void }) {
  const report = migration.report;

  if (isBeingChecked(migration)) {
    return (
      <Banner tone="plain">
        <span className="inline-flex items-center gap-2">
          <Spinner />
          Checking the file. Every record, reference and file is read; a large export takes a few minutes.
        </span>
      </Banner>
    );
  }
  if (migration.bundleState === "FAILED") {
    return <Banner tone="danger">The check could not finish. Upload the file again.</Banner>;
  }
  if (!report) return null;

  const shown = report.problems;
  return (
    <div className="flex flex-col gap-3.5">
      {report.problemCount === 0 ? (
        <Banner tone="good">
          No problems. Every record matches the format, every reference resolves and every file's checksum matches.{" "}
          <button type="button" onClick={onMap} className="font-medium text-u-accent hover:underline">
            Go to Map
          </button>
        </Banner>
      ) : (
        <>
          <Banner tone="danger">
            {formatCount(report.problemCount)} {report.problemCount === 1 ? "problem" : "problems"}. Nothing is loaded
            from a file with problems: fix the export, or ask the firm for a new one, and upload it again.
          </Banner>
          <div className="overflow-hidden rounded-lg border border-u-border-strong bg-u-surface">
            <div role="table" aria-label="Problems" className="overflow-x-auto">
              <div role="row" className={cn(PROBLEM_GRID, "border-b border-u-border-strong bg-u-sunken py-2.5")}>
                {["File", "Line", "Record", "Field", "Problem"].map((heading) => (
                  <span key={heading} role="columnheader" className="type-micro-label font-mono text-u-text3">
                    {heading}
                  </span>
                ))}
              </div>
              {shown.map((problem, index) => (
                <div key={index} role="row" className={cn(PROBLEM_GRID, "border-b border-u-border py-2 last:border-b-0")}>
                  <span role="cell" className="truncate font-mono text-xs text-u-text2">{problem.file}</span>
                  <span role="cell" className="font-mono text-xs text-u-text2">
                    {problem.line === 0 ? "—" : formatCount(problem.line)}
                  </span>
                  <span role="cell" className="truncate font-mono text-xs text-u-text2">{problem.recordId ?? "—"}</span>
                  <span role="cell" className="truncate font-mono text-xs text-u-text2">{problem.field ?? "—"}</span>
                  <span role="cell" className="text-note text-u-text">{problemLabel(problem.code)}</span>
                </div>
              ))}
            </div>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2.5">
            <span className="font-mono text-xs text-u-text3">
              Showing {formatCount(shown.length)} of {formatCount(report.problemCount)}. The report keeps the first 500
              and counts the rest.
            </span>
            <Button
              size="sm"
              variant="secondary"
              onClick={() =>
                saveBlob(new Blob([problemsCsv(shown)], { type: "text/csv" }), `${migration.ref}-check.csv`)
              }
            >
              <Icon d={ICONS.download} size={13} />
              Download the report
            </Button>
          </div>
        </>
      )}
      <div className="type-micro-label font-mono text-u-text3">What the bundle holds</div>
      <div className="grid grid-cols-[repeat(auto-fill,minmax(150px,1fr))] gap-2">
        {countsOf(report.recordCounts).map((count) => (
          <div key={count.entity} className="rounded-lg border border-u-border-strong bg-u-surface px-3 py-2.5">
            <span className="type-micro-label block font-mono text-u-text3">{count.label}</span>
            <span className="text-subhead font-semibold tabular-nums">{count.value}</span>
          </div>
        ))}
      </div>
    </div>
  );
}

function Banner({ tone, children }: { tone: "good" | "danger" | "plain"; children: React.ReactNode }) {
  return (
    <div
      role="status"
      className={cn(
        "flex items-start gap-2.5 rounded-lg border px-3.5 py-3 text-body",
        tone === "good" && "border-u-direct/35 bg-u-direct-tint",
        tone === "danger" && "border-u-offlimits/35 bg-u-offlimits-tint",
        tone === "plain" && "border-u-border-strong bg-u-surface",
      )}
    >
      {tone === "good" && (
        <span className="mt-0.5 flex-none text-u-direct">
          <Icon d={ICONS.checkCircle} size={16} />
        </span>
      )}
      {tone === "danger" && (
        <span className="mt-0.5 flex-none text-u-offlimits">
          <Icon d={ICONS.warning} size={16} />
        </span>
      )}
      <div className="min-w-0">{children}</div>
    </div>
  );
}
