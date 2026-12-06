import { useQuery } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { PageHeader } from "../../../../components/layout/PageHeader";
import { Button, FormError, LinesSkeleton, SegmentedControl } from "../../../../components/ui";
import { Chip } from "../../../../components/ui/Chip";
import { PaginationBar } from "../../../../components/ui/PaginationBar";
import { ToolbarSearch } from "../../../../components/ui/Toolbar";
import { useAuth } from "../../../auth/AuthProvider";
import { cn } from "../../../../lib/cn";
import { formatInstantDate, formatInstantDateTime } from "../../../../lib/datetime/format";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { useAddressedPanel } from "../../../../lib/useAddressedPanel";
import { useWording } from "../../../../lib/wording/useWording";
import { PlatformTwoFactorRequired } from "../../components/PlatformTwoFactorRequired";
import * as wordingApi from "../api/wordingApi";
import type { WordingEntry, WordingKind, WordingSurface } from "../api/types";
import { ChangeLines } from "../components/ChangeLines";
import { MoveReleaseDialog } from "../components/MoveReleaseDialog";
import { PublishWordingDialog } from "../components/PublishWordingDialog";
import { WordingEditorDrawer } from "../components/WordingEditorDrawer";
import { WordingPill } from "../components/WordingPill";
import {
  draftTextOf,
  KIND_LABELS,
  matchesFilter,
  matchesSearch,
  statusOf,
  SURFACE_LABELS,
  WORDING_PATH,
  WORDING_RELEASES_PATH,
  type WordingFilter,
} from "../lib/wordingLabels";
import { platformWording } from "../wording";

type WordingTab = "texts" | "releases";

const TEXTS = ["subtitle", "draftsBanner", "cannotPublish", "legend", "noMatch", "noReleaseChanges", "readFailed", "readFailedBody"] as const;

const FILTERS: readonly { key: WordingFilter; label: string }[] = [
  { key: "all", label: "All" },
  { key: "edited", label: "Edited" },
  { key: "drafts", label: "Drafts" },
  { key: "changed", label: "Shipped text changed" },
];

const ROW_GRID =
  "grid min-w-[940px] grid-cols-[minmax(150px,1fr)_100px_minmax(260px,2.6fr)_136px_132px_56px] items-start gap-3.5 px-4";

/** Platform → Wording: the English people read, by page, drafted here and published as releases. */
export default function WordingPage({ tab }: { tab: WordingTab }) {
  const navigate = useNavigate();
  const { user } = useAuth();
  const canPublish = user?.platformActions.includes("WORDING_PUBLISH") ?? false;
  const words = useWording(platformWording, TEXTS);
  const [publishing, setPublishing] = useState(false);

  const { data, isPending, isError, error, refetch } = useQuery({
    queryKey: wordingApi.WORDING_ENTRIES_KEY,
    queryFn: ({ signal }) => wordingApi.listEntries(signal),
  });
  const drafts = useMemo(() => (data?.entries ?? []).filter((entry) => entry.draft !== null), [data]);
  const releases = useQuery({
    queryKey: wordingApi.WORDING_RELEASES_KEY,
    queryFn: ({ signal }) => wordingApi.listReleases(signal),
  });
  const nextVersion = Math.max(0, ...(releases.data ?? []).map((release) => release.version)) + 1;

  if (codeOf(error) === "PLATFORM_TWO_FACTOR_REQUIRED") return <PlatformTwoFactorRequired />;

  return (
    <div>
      <PageHeader
        title="Wording"
        subtitle={words.subtitle()}
        action={
          <SegmentedControl
            label="Wording"
            value={tab}
            onChange={(next) => navigate(next === "texts" ? WORDING_PATH : WORDING_RELEASES_PATH)}
            options={[
              { value: "texts", label: "Texts" },
              { value: "releases", label: "Releases" },
            ]}
          />
        }
      />

      {data && drafts.length > 0 && (
        <div role="status" className="mb-4 flex flex-wrap items-center gap-3 rounded-lg border border-u-signal bg-u-signal-tint px-3.5 py-2.5">
          <Icon d={ICONS.warning} size={16} className="flex-none text-u-signal" />
          <span className="min-w-[220px] flex-1 text-body">
            <span className="font-medium">
              {drafts.length} unpublished {drafts.length === 1 ? "change" : "changes"}
            </span>
            <span className="text-u-text2"> · {words.draftsBanner({ version: data.liveVersion })}</span>
          </span>
          {canPublish ? (
            // Held until the releases are read: the dialog names the release it will publish.
            <Button size="sm" disabled={!releases.isSuccess} onClick={() => setPublishing(true)}>
              Review and publish
            </Button>
          ) : (
            <span className="text-xs text-u-text2">{words.cannotPublish()}</span>
          )}
        </div>
      )}

      {isPending ? (
        <LinesSkeleton lines={8} />
      ) : isError ? (
        <div role="alert" className="my-6 rounded-lg border border-u-border bg-u-sunken px-5 py-10 text-center">
          <div className="text-body font-semibold">{words.readFailed()}</div>
          <p className="mx-auto mb-3.5 mt-1.5 max-w-[420px] text-xs text-u-text3">{words.readFailedBody()}</p>
          <Button size="sm" variant="secondary" onClick={() => void refetch()}>
            Try again
          </Button>
        </div>
      ) : tab === "texts" ? (
        <TextsTab entries={data.entries} noMatch={words.noMatch()} legend={words.legend()} />
      ) : (
        <ReleasesTab canMove={canPublish} liveVersion={data.liveVersion} emptyChanges={words.noReleaseChanges()} />
      )}

      {publishing && data && (
        <PublishWordingDialog
          drafts={drafts}
          liveVersion={data.liveVersion}
          nextVersion={nextVersion}
          onClose={() => setPublishing(false)}
        />
      )}
    </div>
  );
}

const PAGE_SIZE = 50;

function TextsTab({ entries, noMatch, legend }: { entries: WordingEntry[]; noMatch: string; legend: string }) {
  const panel = useAddressedPanel("text");
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<WordingFilter>("all");
  const [page, setPage] = useState("all");
  const [kind, setKind] = useState<WordingKind | "all">("all");
  const [surface, setSurface] = useState<WordingSurface | "all">("all");
  const [pageIndex, setPageIndex] = useState(0);
  const [pageSize, setPageSize] = useState(PAGE_SIZE);

  const pages = useMemo(() => [...new Set(entries.map((entry) => entry.page))].sort(), [entries]);
  const kinds = useMemo(() => [...new Set(entries.map((entry) => entry.kind))].sort(), [entries]);
  const counts = useMemo(() => countsBySurface(entries), [entries]);
  const rows = useMemo(
    () =>
      entries.filter(
        (entry) =>
          (surface === "all" || entry.surface === surface) &&
          (page === "all" || entry.page === page) &&
          (kind === "all" || entry.kind === kind) &&
          matchesFilter(entry, filter) &&
          matchesSearch(entry, query),
      ),
    [entries, surface, page, kind, filter, query],
  );
  // A discard or a narrower filter can leave the page past the end: draw the last one rather than nothing.
  const shownPage = Math.min(pageIndex, Math.max(0, Math.ceil(rows.length / pageSize) - 1));
  const shown = rows.slice(shownPage * pageSize, (shownPage + 1) * pageSize);
  const open = entries.find((entry) => entry.key === panel.value) ?? null;
  const narrow = (apply: () => void) => {
    apply();
    setPageIndex(0);
  };

  return (
    <>
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <ToolbarSearch
          value={query}
          onChange={(next) => narrow(() => setQuery(next))}
          label="Search wording"
          placeholder="Search wording or key..."
          className="w-[280px] max-w-full"
        />
        <select
          aria-label="Page"
          value={page}
          onChange={(event) => narrow(() => setPage(event.target.value))}
          className="rounded-md border border-u-border-strong bg-u-surface px-2.5 py-2 text-body text-u-text2 focus:border-u-accent"
        >
          <option value="all">All pages</option>
          {pages.map((name) => (
            <option key={name} value={name}>
              {name}
            </option>
          ))}
        </select>
        <select
          aria-label="Kind"
          value={kind}
          onChange={(event) => narrow(() => setKind(event.target.value as WordingKind | "all"))}
          className="rounded-md border border-u-border-strong bg-u-surface px-2.5 py-2 text-body text-u-text2 focus:border-u-accent"
        >
          <option value="all">All kinds</option>
          {kinds.map((name) => (
            <option key={name} value={name}>
              {KIND_LABELS[name]}
            </option>
          ))}
        </select>
        <div role="radiogroup" aria-label="Show" className="flex flex-wrap gap-1.5">
          {FILTERS.map(({ key, label }) => (
            <Chip key={key} role="radio" aria-checked={filter === key} selected={filter === key} onClick={() => narrow(() => setFilter(key))}>
              {key === "drafts" ? `${label} · ${entries.filter((entry) => entry.draft).length}` : label}
            </Chip>
          ))}
        </div>
      </div>

      <div role="radiogroup" aria-label="Where it appears" className="mb-2.5 flex gap-4 border-b border-u-border">
        {(["all", "SCREENS", "EMAILS", "REPORTS"] as const).map((key) => (
          <button
            key={key}
            type="button"
            role="radio"
            aria-checked={surface === key}
            onClick={() => narrow(() => setSurface(key))}
            className={cn(
              "-mb-px border-b-2 px-0.5 py-2 text-body font-medium",
              surface === key ? "border-u-accent text-u-text" : "border-transparent text-u-text2 hover:text-u-text",
            )}
          >
            {key === "all" ? "All" : SURFACE_LABELS[key]}{" "}
            <span className="font-u-num text-xs text-u-text3">{counts[key].toLocaleString("en-GB")}</span>
          </button>
        ))}
      </div>

      <div className="overflow-hidden rounded-lg border border-u-border-strong bg-u-surface">
        <div role="table" aria-label="Wording" className="overflow-x-auto">
          <div role="row" className={cn(ROW_GRID, "items-center border-b border-u-border-strong bg-u-sunken py-2.5")}>
            {["Where", "Kind", "Text people read", "Status", "Last change"].map((heading) => (
              <span key={heading} role="columnheader" className="type-micro-label font-mono text-u-text3">
                {heading}
              </span>
            ))}
            <span role="columnheader" />
          </div>
          {shown.map((entry) => (
            <WordingRow key={entry.key} entry={entry} isOpen={entry.key === panel.value} onOpen={() => panel.open(entry.key)} />
          ))}
          {rows.length === 0 && (
            <div className="px-4 py-10 text-center">
              <div className="text-body text-u-text3">{noMatch}</div>
              <Button
                size="xs"
                variant="secondary"
                className="mx-auto mt-3"
                onClick={() =>
                  narrow(() => {
                    setQuery("");
                    setFilter("all");
                    setPage("all");
                    setKind("all");
                    setSurface("all");
                  })
                }
              >
                Clear filters
              </Button>
            </div>
          )}
        </div>
      </div>
      <div className="mt-3">
        <PaginationBar page={shownPage} size={pageSize} totalCount={rows.length} onPage={setPageIndex} onSize={setPageSize} autoHide />
      </div>
      <div className="mt-2 flex flex-wrap gap-4 text-xs text-u-text3">
        <span>
          {rows.length.toLocaleString("en-GB")} of {entries.length.toLocaleString("en-GB")} texts
        </span>
        <span>{legend}</span>
      </div>

      {open && <WordingEditorDrawer key={open.key} entry={open} onClose={panel.close} />}
    </>
  );
}

function WordingRow({ entry, isOpen, onOpen }: { entry: WordingEntry; isOpen: boolean; onOpen: () => void }) {
  const status = statusOf(entry);
  const draft = draftTextOf(entry);
  return (
    <div
      role="row"
      // A mouse convenience only: Edit is the row's keyboard-reachable way in.
      onClick={onOpen}
      className={cn(ROW_GRID, "cursor-pointer border-b border-u-border py-3 last:border-b-0 hover:bg-u-sunken", isOpen && "bg-u-sunken")}
    >
      <span role="cell" className="block min-w-0">
        <span className="block text-body font-semibold text-u-text">{entry.page}</span>
        <span className="block text-xs text-u-text2">{entry.area}</span>
        <span className="mt-0.5 block truncate font-u-num text-xs text-u-text3">{entry.key}</span>
      </span>
      <span role="cell">
        <WordingPill tone="plain">{KIND_LABELS[entry.kind]}</WordingPill>
      </span>
      <span role="cell" className="block min-w-0">
        <span className="block text-body text-u-text">
          <WithPlaceholders text={entry.servedText} />
        </span>
        {draft !== null && <span className="mt-1 block text-xs text-u-signal">Draft: {draft}</span>}
        {draft === null && entry.liveText !== null && (
          <span className="mt-1 block text-xs text-u-text3">Shipped: {entry.shippedText}</span>
        )}
      </span>
      <span role="cell">
        <WordingPill tone={status.tone}>{status.label}</WordingPill>
      </span>
      <span role="cell" className="text-xs text-u-text2">
        {entry.draft
          ? `Draft · ${formatInstantDateTime(entry.draft.updatedAt)}${entry.draft.updatedBy ? ` · ${entry.draft.updatedBy}` : ""}`
          : entry.lastChangedAt
            ? `${formatInstantDate(entry.lastChangedAt)} · ${entry.lastChangedBy ?? "Former member"}`
            : "Shipped"}
      </span>
      <span role="cell" className="flex justify-end">
        <button
          type="button"
          aria-label={`Edit ${entry.page}, ${entry.area}`}
          onClick={(event) => {
            // The row would open it again on the bubbled click, pushing a second history entry.
            event.stopPropagation();
            onOpen();
          }}
          className="rounded-md border border-u-border-strong px-2.5 py-1 text-xs font-medium text-u-text2 hover:text-u-text"
        >
          Edit
        </button>
      </span>
    </div>
  );
}

/** The words in braces drawn as what they are: filled in for each reader. */
function WithPlaceholders({ text }: { text: string }) {
  return text.split(/(\{[A-Za-z][A-Za-z0-9]*\})/).map((part, index) =>
    /^\{/.test(part) ? (
      <span key={index} className="font-u-num text-xs text-u-accent">
        {part}
      </span>
    ) : (
      <span key={index}>{part}</span>
    ),
  );
}

function ReleasesTab({ canMove, liveVersion, emptyChanges }: { canMove: boolean; liveVersion: number; emptyChanges: string }) {
  const [selected, setSelected] = useState<number | null>(null);
  const [moving, setMoving] = useState<number | null>(null);
  const releases = useQuery({
    queryKey: wordingApi.WORDING_RELEASES_KEY,
    queryFn: ({ signal }) => wordingApi.listReleases(signal),
  });
  const version = selected ?? liveVersion;
  const release = useQuery({
    queryKey: wordingApi.WORDING_RELEASE_KEY(version),
    queryFn: ({ signal }) => wordingApi.getRelease(version, signal),
  });
  const entries = useQuery({ queryKey: wordingApi.WORDING_ENTRIES_KEY, queryFn: ({ signal }) => wordingApi.listEntries(signal) });
  const whereOf = (key: string) => {
    const entry = entries.data?.entries.find((candidate) => candidate.key === key);
    return entry ? `${entry.page} › ${entry.area}` : key;
  };

  if (releases.isPending) return <LinesSkeleton lines={6} />;
  if (releases.isError) return <FormError message={messageFor(releases.error)} />;

  return (
    <div className="flex flex-wrap items-start gap-5">
      <ul className="min-w-0 flex-[1_1_380px] overflow-hidden rounded-lg border border-u-border-strong">
        {releases.data.map((summary) => (
          <li
            key={summary.version}
            className={cn(
              "border-b border-l-2 border-b-u-border px-4 py-3.5 last:border-b-0",
              summary.version === version ? "border-l-u-accent bg-u-sunken" : "border-l-transparent",
            )}
          >
            <button type="button" aria-pressed={summary.version === version} onClick={() => setSelected(summary.version)} className="block w-full text-left">
              <span className="flex flex-wrap items-center gap-2">
                <span className="font-u-num text-body font-medium">Release {summary.version}</span>
                {summary.live && <WordingPill tone="edited">Live</WordingPill>}
                <span className="text-xs text-u-text3">
                  {summary.changeCount ? `${summary.changeCount} ${summary.changeCount === 1 ? "change" : "changes"}` : "Shipped wording"}
                </span>
              </span>
              <span className="mt-1 block text-body text-u-text">{summary.note}</span>
              <span className="mt-0.5 block text-xs text-u-text3">
                {formatInstantDate(summary.publishedAt)} · {summary.publishedBy ?? "Shipped"}
              </span>
            </button>
            {canMove && !summary.live && (
              <Button size="xs" variant="secondary" className="mt-2.5" onClick={() => setMoving(summary.version)}>
                {summary.version < liveVersion ? `Roll back to release ${summary.version}` : `Put release ${summary.version} live`}
              </Button>
            )}
          </li>
        ))}
      </ul>
      <section aria-label="Release changes" className="min-w-0 flex-[1.4_1_420px] rounded-lg border border-u-border bg-u-sunken p-4">
        <h2 className="text-body font-semibold">
          Release {version}
          {version === liveVersion ? " · live" : ""}
        </h2>
        {release.isPending ? (
          <LinesSkeleton lines={3} />
        ) : release.isError ? (
          <FormError message={messageFor(release.error)} />
        ) : (
          <>
            <p className="mb-3.5 mt-1 text-xs text-u-text3">
              {release.data.note} · {formatInstantDate(release.data.publishedAt)} · {release.data.publishedBy ?? "Shipped"}
            </p>
            {release.data.changes.length === 0 && <p className="text-body text-u-text3">{emptyChanges}</p>}
            {release.data.changes.map((change) => (
              <ChangeLines key={change.key} where={whereOf(change.key)} textKey={change.key} from={change.from} to={change.to} />
            ))}
          </>
        )}
      </section>
      {moving !== null && <MoveReleaseDialog version={moving} liveVersion={liveVersion} onClose={() => setMoving(null)} />}
    </div>
  );
}

function countsBySurface(entries: WordingEntry[]): Record<WordingSurface | "all", number> {
  const counts: Record<WordingSurface | "all", number> = { all: entries.length, SCREENS: 0, EMAILS: 0, REPORTS: 0 };
  entries.forEach((entry) => {
    counts[entry.surface] += 1;
  });
  return counts;
}
