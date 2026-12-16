import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import { useEffect, useMemo, useState, type Dispatch, type ReactNode, type SetStateAction } from "react";
import { Link } from "react-router-dom";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { EmptyState, FullscreenButton, useToast } from "../../../../components/ui";
import { ColumnPicker, hideableColumnsOf } from "../../../../components/ui/ColumnPicker";
import { CompanyLogo } from "../../../../components/ui/CompanyLogo";
import { DataGrid } from "../../../../components/ui/DataGrid";
import { GridFilterButton } from "../../../../components/ui/GridFilters";
import { PaginationBar } from "../../../../components/ui/PaginationBar";
import { SelectionAction, SelectionActionBar } from "../../../../components/ui/SelectionActionBar";
import { SelectionCheckbox } from "../../../../components/ui/SelectionCheckbox";
import { cn } from "../../../../lib/cn";
import { messageFor } from "../../../../lib/errorCodes";
import { useColumnVisibility } from "../../../../lib/useColumnVisibility";
import { useDebouncedValue } from "../../../../lib/useComboboxList";
import { useDataGridTable } from "../../../../lib/useDataGridTable";
import { isBelowTableWidth } from "../../../../lib/viewport";
import { FULLSCREEN_PANEL, useFullscreen } from "../../../../lib/useFullscreen";
import { EMPTY_GRID_LAYOUT, layoutColumnsOf, useGridLayout } from "../../../../lib/useGridLayout";
import { useAddressedGridPaging } from "../../../../lib/useGridPaging";
import * as poolApi from "../../api/poolApi";
import type { PoolFilters, PoolRow, PoolSortField } from "../../api/types";
import {
  CONSENT_ONLY_POOL_COLUMNS,
  DEFAULT_POOL_COLUMN_VISIBILITY,
  POOL_COLUMN_PINNING,
  poolColumnsFor,
  poolTableFeatures,
} from "../../lib/poolColumns";
import { poolColumnFilters, type PoolTextFilters } from "../../lib/poolFilters";
import { usePipelineCatalog } from "../../../workspace/lib/usePipelineCatalog";
import { usePoolLookups } from "../../lib/usePoolLookups";
import { AddToPositionDialog } from "./AddToPositionDialog";
import { PeopleToolbar } from "./PeopleToolbar";
import { SetOwnerDialog } from "./SetOwnerDialog";
import { TagPeopleDialog } from "./TagPeopleDialog";
import { SendPrivacyNoticeDialog } from "./SendPrivacyNoticeDialog";
import { AskConsentByEmailDialog } from "../consent/AskConsentByEmailDialog";
import { useConsentTracking } from "../../lib/useConsentTracking";
import { useDataProtection } from "../../lib/useDataProtection";
import { withoutConsentOf } from "../../lib/consentStanding";
import { candidatesWording } from "../../wording";

const POOL_LAYOUT_COLUMNS = layoutColumnsOf(poolColumnsFor(new Map(), new Map()));
const HIDEABLE_POOL_COLUMNS = hideableColumnsOf(poolColumnsFor(new Map(), new Map()));
const NOTHING_SELECTED: RowSelectionState = {};

type BulkDialog = "position" | "tag" | "owner" | "notice" | "consent" | null;

/**
 * The People view of the Candidates page: everyone the workspace holds, searched, filtered and sorted
 * by the server, with the selection bar's bulk actions over the people ticked. In universe's frame: every
 * column filters from its header menu, the toolbar's Filter button lists them and Columns shows or hides them.
 */
export function PeopleView({
  toggle,
  filters,
  onFiltersChange,
  onOpen,
  onExport,
  exporting,
}: {
  /** The People | Activity switch, drawn first in this view's toolbar. */
  toggle: ReactNode;
  filters: PoolFilters;
  onFiltersChange: Dispatch<SetStateAction<PoolFilters>>;
  onOpen: (personId: string) => void;
  onExport: (personIds: string[]) => void;
  exporting: boolean;
}) {
  const lookups = usePoolLookups();
  const queryClient = useQueryClient();
  const { offered: dataProtection } = useDataProtection();
  const tracking = useConsentTracking();
  const paging = useAddressedGridPaging("page", 50);
  const { catalog } = usePipelineCatalog();
  const [query, setQuery] = useState(filters.q);
  // Seeded from the page's filters, as the search is: switching to Activity unmounts this view, and a box
  // starting empty would have its debounce write the empty value back over the filter still in force.
  const [textFilters, setTextFilters] = useState<PoolTextFilters>(() => ({
    name: filters.name,
    title: filters.title,
    company: filters.company,
  }));
  const [isFullscreen, toggleFullscreen] = useFullscreen();
  const [rowSelection, setRowSelection] = useState<RowSelectionState>(NOTHING_SELECTED);
  const [asCards] = useState(isBelowTableWidth);
  const [dialog, setDialog] = useState<BulkDialog>(null);
  const toast = useToast();
  const refreshing = useMutation({
    mutationFn: (personIds: string[]) => refreshResearchInBatches(personIds),
    onSuccess: (sent) =>
      toast.success(
        sent === 0
          ? candidatesWording.text("peopleView.nobodyTickedHasALinkedinToast")
          : sent === 1
            ? candidatesWording.text("peopleView.refreshingResearchForOnePersonToast")
            : candidatesWording.text("peopleView.refreshingResearchForProfilesUpdateToast", { sent }),
      ),
    onError: (error) => toast.error(messageFor(error)),
  });
  const [layout, setLayout] = useGridLayout("candidatePool", POOL_LAYOUT_COLUMNS);
  const [columnVisibility, setColumnVisibility] = useColumnVisibility(
    "candidatePool",
    "workspace",
    DEFAULT_POOL_COLUMN_VISIBILITY,
  );
  const { reset: resetPaging, clampTo, page: pageIndex, size: pageSize } = paging;
  const settledQuery = useDebouncedValue(query);
  const settledText = useDebouncedValue(textFilters);

  useEffect(() => {
    onFiltersChange((current) => (current.q === settledQuery ? current : { ...current, q: settledQuery }));
  }, [settledQuery, onFiltersChange]);
  useEffect(() => {
    onFiltersChange((current) =>
      current.name === settledText.name && current.title === settledText.title && current.company === settledText.company
        ? current
        : { ...current, ...settledText },
    );
  }, [settledText, onFiltersChange]);

  // The selection is what the bulk actions count and summarise, and they can only see the rows on
  // screen — so a new question, or a turned page, starts it again.
  useEffect(() => {
    resetPaging();
    setRowSelection(NOTHING_SELECTED);
  }, [filters, resetPaging]);
  useEffect(() => {
    setRowSelection(NOTHING_SELECTED);
  }, [pageIndex, pageSize]);

  const page = useQuery({
    queryKey: poolApi.POOL_PAGE_KEY(filters, paging.page, paging.size),
    queryFn: ({ signal }) => poolApi.listPool(filters, paging.page, paging.size, signal),
    placeholderData: keepPreviousData,
  });
  const rows = page.data?.people ?? [];
  const totalCount = page.data?.totalCount;
  useEffect(() => {
    if (totalCount !== undefined) clampTo(totalCount);
  }, [clampTo, totalCount]);
  const selectedIds = useMemo(() => Object.keys(rowSelection), [rowSelection]);

  const columns = useMemo(
    () =>
      poolColumnsFor(lookups.tagsById, lookups.membersByUserId).filter(
        (column) => tracking.on || !CONSENT_ONLY_POOL_COLUMNS.includes(column.id ?? ""),
      ),
    [lookups.tagsById, lookups.membersByUserId, tracking.on],
  );
  const table = useDataGridTable<typeof poolTableFeatures, PoolRow, PoolSortField>({
    features: poolTableFeatures,
    columns,
    data: rows,
    getRowId: (row) => row.personId,
    pinning: POOL_COLUMN_PINNING,
    sort: { field: filters.sort, direction: filters.direction },
    onSortChange: (sort) => onFiltersChange((current) => ({ ...current, sort: sort.field, direction: sort.direction })),
    columnVisibility,
    onColumnVisibilityChange: setColumnVisibility,
    layout,
    onLayoutChange: setLayout,
    rowSelection,
    onRowSelectionChange: setRowSelection,
  });

  const columnFilters = poolColumnFilters(filters, onFiltersChange, textFilters, setTextFilters, {
    tags: lookups.tags,
    staff: lookups.staff,
    positions: lookups.positions,
    countries: page.data?.countries ?? [],
    catalog,
    showsPrivacyViews: dataProtection,
    showsConsent: tracking.on,
  });

  const tickedOnPage = rows.filter((row) => rowSelection[row.personId]).length;
  const selectedPeople = selectedIds.length;
  const poolIsEmpty = page.isSuccess && page.data.poolSize === 0;

  return (
    <div className={cn("flex min-h-0 flex-1 flex-col", isFullscreen && FULLSCREEN_PANEL)}>
      <PeopleToolbar
        toggle={toggle}
        filter={
          <GridFilterButton
            filters={columnFilters}
            resultLabel={
              page.data ? `${page.data.totalCount.toLocaleString()} of ${page.data.poolSize.toLocaleString()} people` : undefined
            }
          />
        }
        columns={
          <ColumnPicker
            variant="toolbar"
            columns={tracking.on ? HIDEABLE_POOL_COLUMNS : HIDEABLE_POOL_COLUMNS.filter((column) => !CONSENT_ONLY_POOL_COLUMNS.includes(column.id))}
            visibility={columnVisibility}
            defaults={DEFAULT_POOL_COLUMN_VISIBILITY}
            onChange={setColumnVisibility}
            onResetLayout={() => setLayout(EMPTY_GRID_LAYOUT)}
          />
        }
        query={query}
        onQueryChange={setQuery}
        shown={page.data?.totalCount ?? null}
        pool={page.data?.poolSize ?? null}
        canExportView={selectedPeople === 0}
        exporting={exporting}
        onExportView={() => onExport([])}
      />

      <div className="flex min-h-0 flex-1">
        <div className="flex min-w-0 flex-1 flex-col gap-3 p-2">
          {poolIsEmpty ? (
            <EmptyState
              icon={<Icon d={ICONS.candidates} size={22} />}
              title="No candidates yet"
              body={candidatesWording.text("peopleView.everyoneYourTeamMapsOn")}
            >
              <Link to="/positions" className="font-mono text-[12.5px] font-semibold text-u-accent hover:underline">
                Go to your positions
              </Link>
            </EmptyState>
          ) : (
            <>
              <div className="flex min-h-0 flex-1 flex-col">
                <DataGrid
                  table={table}
                  label="Candidates"
                  columnFilters={columnFilters}
                  layout={layout}
                  onLayoutChange={setLayout}
                  loading={page.isPending}
                  error={page.isError}
                  errorMessage={page.isError
                    ? messageFor(page.error)
                    : candidatesWording.text("peopleView.theCandidatesCouldNotBe")}
                  emptyMessage={candidatesWording.text("peopleView.nobodyMatchesLoosenAFilter")}
                  onRowClick={(row) => onOpen(row.personId)}
                  renderCard={asCards ? (row) => (
                    <PersonCard
                      row={row}
                      selected={Boolean(rowSelection[row.personId])}
                      onToggle={table.getRow(row.personId).getToggleSelectedHandler()}
                      onOpen={() => onOpen(row.personId)}
                    />
                  ) : undefined}
                  headerLead={
                    <SelectionCheckbox
                      checked={rows.length > 0 && tickedOnPage === rows.length}
                      indeterminate={tickedOnPage > 0 && tickedOnPage < rows.length}
                      label="Select every person shown"
                      onChange={() =>
                        setRowSelection((current) => {
                          const next = { ...current };
                          const all = rows.length > 0 && rows.every((row) => current[row.personId]);
                          for (const row of rows) {
                            if (all) delete next[row.personId];
                            else next[row.personId] = true;
                          }
                          return next;
                        })
                      }
                    />
                  }
                  rowLead={(row) => (
                    <SelectionCheckbox
                      checked={Boolean(rowSelection[row.personId])}
                      label={`Select ${row.fullName}`}
                      onChange={table.getRow(row.personId).getToggleSelectedHandler()}
                    />
                  )}
                />
                {selectedPeople > 0 && (
                  <SelectionActionBar
                    count={selectedPeople}
                    noun="person"
                    plural="people"
                    onClear={() => setRowSelection(NOTHING_SELECTED)}
                  >
                    <SelectionAction icon={ICONS.position} label="Add to position" onClick={() => setDialog("position")} />
                    <SelectionAction icon={ICONS.tag} label="Tag" onClick={() => setDialog("tag")} />
                    <SelectionAction icon={ICONS.profile} label="Set owner" onClick={() => setDialog("owner")} />
                    <SelectionAction
                      icon={ICONS.sparkle}
                      label={refreshing.isPending ? "Refreshing…" : "Refresh research"}
                      disabled={refreshing.isPending}
                      onClick={() => refreshing.mutate(selectedIds)}
                    />
                    {dataProtection && (
                      <SelectionAction icon={ICONS.mail} label="Privacy notice" onClick={() => setDialog("notice")} />
                    )}
                    {tracking.canAsk && (
                      <SelectionAction icon={ICONS.shield} label="Ask for consent" onClick={() => setDialog("consent")} />
                    )}
                    <SelectionAction
                      icon={ICONS.exportOut}
                      label={exporting ? "Exporting…" : "Export"}
                      disabled={exporting}
                      onClick={() => onExport(selectedIds)}
                    />
                  </SelectionActionBar>
                )}
              </div>
              <PaginationBar
                page={paging.page}
                size={paging.size}
                totalCount={page.data?.totalCount ?? 0}
                onPage={paging.setPage}
                onSize={paging.setSize}
                trailing={<FullscreenButton active={isFullscreen} onToggle={toggleFullscreen} />}
              />
            </>
          )}
        </div>
      </div>

      {dialog === "position" && (
        <AddToPositionDialog
          open
          onClose={() => setDialog(null)}
          personIds={selectedIds}
          targetName={selectedPeople === 1 ? (rows.find((row) => rowSelection[row.personId])?.fullName ?? null) : null}
          alreadyInByPosition={alreadyInByPositionOf(rows, rowSelection)}
          positions={lookups.workablePositions}
          withoutConsentFor={tracking.on ? (projectId) => withoutConsentOf(rows, rowSelection, projectId) : undefined}
          onDone={() => setRowSelection(NOTHING_SELECTED)}
        />
      )}
      {dialog === "tag" && (
        <TagPeopleDialog
          open
          onClose={() => setDialog(null)}
          personIds={selectedIds}
          holdersByTag={holdersByTagOf(rows, rowSelection)}
          tags={lookups.offeredTags}
          onDone={() => setRowSelection(NOTHING_SELECTED)}
        />
      )}
      {dialog === "notice" && (
        <SendPrivacyNoticeDialog
          target={{
            kind: "selection",
            people: selectedIds.map((personId) => ({
              personId,
              fullName: rows.find((row) => row.personId === personId)?.fullName ?? "Someone",
            })),
          }}
          onClose={() => setDialog(null)}
          onSent={() => {
            setRowSelection(NOTHING_SELECTED);
            void queryClient.invalidateQueries({ queryKey: poolApi.POOL_KEY });
          }}
        />
      )}
      {dialog === "consent" && tracking.canAsk && tracking.firm && (
        <AskConsentByEmailDialog
          target={{
            kind: "selection",
            people: selectedIds.map((personId) => ({
              personId,
              fullName: rows.find((row) => row.personId === personId)?.fullName ?? "Someone",
            })),
          }}
          firm={tracking.firm}
          onClose={() => setDialog(null)}
          onSent={() => {
            setRowSelection(NOTHING_SELECTED);
            void queryClient.invalidateQueries({ queryKey: poolApi.POOL_KEY });
          }}
        />
      )}
      {dialog === "owner" && (
        <SetOwnerDialog
          open
          onClose={() => setDialog(null)}
          personIds={selectedIds}
          staff={lookups.staff}
          onDone={() => setRowSelection(NOTHING_SELECTED)}
        />
      )}
    </div>
  );
}

/** How many of the ticked people on this page each position already holds. */
/** The server takes fifty a request; a larger page is sent fifty at a time. */
async function refreshResearchInBatches(personIds: string[]): Promise<number> {
  let sent = 0;
  for (let start = 0; start < personIds.length; start += 50) {
    sent += (await poolApi.refreshResearchOfPeople(personIds.slice(start, start + 50))).changed;
  }
  return sent;
}

function alreadyInByPositionOf(rows: PoolRow[], selection: RowSelectionState): Map<string, number> {
  const counts = new Map<string, number>();
  for (const row of rows) {
    if (!selection[row.personId]) continue;
    for (const position of row.positions) {
      counts.set(position.projectId, (counts.get(position.projectId) ?? 0) + 1);
    }
  }
  return counts;
}

/** How many of the ticked people on this page hold each tag. */
function holdersByTagOf(rows: PoolRow[], selection: RowSelectionState): Map<string, number> {
  const counts = new Map<string, number>();
  for (const row of rows) {
    if (!selection[row.personId]) continue;
    for (const tagId of row.tagIds) counts.set(tagId, (counts.get(tagId) ?? 0) + 1);
  }
  return counts;
}

/** A person as a phone lists them: who, where, the latest position they are on — a tap opens the drawer. */
function PersonCard({
  row,
  selected,
  onToggle,
  onOpen,
}: {
  row: PoolRow;
  selected: boolean;
  onToggle: (event: unknown) => void;
  onOpen: () => void;
}) {
  const latest = row.positions[0];
  const where = [row.companyName, row.locationCity ?? row.locationCountry].filter(Boolean).join(" · ");
  return (
    <article className="flex items-start gap-3 rounded-u-card border border-u-border bg-u-surface px-3.5 py-3">
      <span className="pt-1.5">
        <SelectionCheckbox checked={selected} label={`Select ${row.fullName}`} onChange={onToggle} />
      </span>
      <button type="button" onClick={onOpen} className="flex min-w-0 flex-1 items-start gap-2.5 text-start">
        <CompanyLogo name={row.companyName ?? row.fullName} logo={row.companyLogoUrl} size={28} />
        <span className="min-w-0 flex-1">
          <span className="flex items-center gap-1.5">
            <span className="truncate text-body font-semibold text-u-text">{row.fullName}</span>
            {row.doNotContact && (
              <span className="flex-none rounded-full bg-u-offlimits/15 px-1.5 text-meta font-medium text-u-offlimits">
                Do not contact
              </span>
            )}
          </span>
          {row.title && <span className="block truncate text-meta text-u-text2">{row.title}</span>}
          {where && <span className="block truncate text-meta text-u-text3">{where}</span>}
          {latest && (
            <span className="mt-1 block truncate text-meta text-u-text3">
              {latest.positionTitle ?? "Position"} · {latest.statusLabel ?? latest.status}
              {row.positions.length > 1 && ` · +${row.positions.length - 1}`}
            </span>
          )}
        </span>
      </button>
    </article>
  );
}
