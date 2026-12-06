import { useQuery } from "@tanstack/react-query";
import { useEffect, useMemo, useState } from "react";
import { PageHeader } from "../../../components/layout/PageHeader";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, EmptyState, TableSkeleton } from "../../../components/ui";
import { ColumnPicker, hideableColumnsOf } from "../../../components/ui/ColumnPicker";
import { healthLabel } from "../../../components/ui/Badge";
import { GridFilterButton } from "../../../components/ui/GridFilters";
import { ListToolbar } from "../../../components/ui/ListToolbar";
import { PaginationBar } from "../../../components/ui/PaginationBar";
import { useColumnVisibility } from "../../../lib/useColumnVisibility";
import { EMPTY_GRID_LAYOUT, layoutColumnsOf, useGridLayout } from "../../../lib/useGridLayout";
import { useAddressedGridPaging } from "../../../lib/useGridPaging";
import { useAddressedPanel } from "../../../lib/useAddressedPanel";
import { useGridSort, WORKSPACE_SCOPE } from "../../../lib/useGridSort";
import { filterSpec, useLocalGridFilters, type LocalGridFilter } from "../../../lib/useLocalGridFilters";
import { useAuth } from "../../auth/AuthProvider";
import { isPureClient, seesEveryPosition } from "../../auth/roles";
import * as clientsApi from "../../clients/api/clientsApi";
import { liveClients } from "../../clients/lib/filtering";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import * as projectsApi from "../api/projectsApi";
import type { Project, ProjectHealth } from "../api/types";
import { NewProjectModal } from "../components/NewProjectModal";
import { ProjectDrawer } from "../components/ProjectDrawer";
import { ProjectsList } from "../components/ProjectsList";
import {
  PROJECT_COLUMN_VISIBILITY,
  PROJECT_SORT_FIELDS,
  projectColumns,
  type ProjectSortField,
} from "../lib/projectColumns";
import { CHIPS, filterProjects, isArchived, type ChipKey } from "../lib/filtering";
import { useAddressedSearch } from "../../../lib/useAddressedSearch";
import { positionsWording } from "../wording";

const PROJECT_LAYOUT_COLUMNS = layoutColumnsOf(projectColumns);
const HIDEABLE_PROJECT_COLUMNS = hideableColumnsOf(projectColumns);

const CHIP_KEYS: ChipKey[] = CHIPS.map((candidate) => candidate.key);

const DEFAULT_CHIP: ChipKey = "active";

const DEFAULT_PROJECT_SORT = { field: "target", direction: "asc" } as const;

const HEALTH_ORDER: readonly ProjectHealth[] = ["OK", "RISK", "OFF", "DONE"];

function projectColumnFilters(projects: readonly Project[]): LocalGridFilter<Project>[] {
  const names = new Map(projects.flatMap((project) => project.team.map((seat) => [seat.memberId, seat.fullName] as const)));
  return [
    filterSpec<Project, ProjectHealth>({
      id: "health",
      label: "Health",
      valuesOf: (project) => (isArchived(project) ? [] : [project.health]),
      labelOf: healthLabel,
      order: HEALTH_ORDER,
    }),
    filterSpec<Project, string>({
      id: "team",
      label: "Team",
      valuesOf: (project) => project.team.map((seat) => seat.memberId),
      labelOf: (memberId) => names.get(memberId) ?? memberId,
    }),
  ];
}

/**
 * Positions: the list the server answers, which is every position for an admin and only the ones the
 * caller holds a seat on for anyone else. Search, stage chips and sortable columns are client-side over
 * one query — a firm's mandate list is tens of rows.
 */
export function ProjectsPage() {
  const { user } = useAuth();
  const vocabulary = useWorkspaceVocabulary();
  const roles = user?.workspace?.roles ?? [];
  const clientOnly = isPureClient(roles);
  const workspaceWide = seesEveryPosition(roles);
  // In the address, so the back link from a position returns to the list as it was left.
  const { query, setQuery, flushQuery, chip, setChip, clear: clearFilters } = useAddressedSearch(
    "stage",
    CHIP_KEYS,
    DEFAULT_CHIP,
  );
  const drawer = useAddressedPanel("position");
  const [modalOpen, setModalOpen] = useState(false);
  const [sort, setSort] = useGridSort<ProjectSortField>(
    "projects",
    WORKSPACE_SCOPE,
    PROJECT_SORT_FIELDS,
    DEFAULT_PROJECT_SORT,
  );
  const [columnVisibility, setColumnVisibility] = useColumnVisibility(
    "projects",
    WORKSPACE_SCOPE,
    PROJECT_COLUMN_VISIBILITY,
  );
  const [layout, setLayout] = useGridLayout("projects", PROJECT_LAYOUT_COLUMNS);
  const paging = useAddressedGridPaging();

  const { data: projects = [], isPending, isError } = useQuery({
    queryKey: projectsApi.PROJECTS_KEY,
    queryFn: projectsApi.projects,
  });
  // Gated on a known user: until the session resolves we can't tell staff from client, and firing the
  // staff-only queries for a client would 403.
  const { data: clients = [] } = useQuery({
    queryKey: clientsApi.CLIENTS_KEY,
    queryFn: clientsApi.clients,
    enabled: Boolean(user) && !clientOnly,
  });
  const columnFilterSpecs = useMemo(() => projectColumnFilters(projects), [projects]);
  const searched = useMemo(
    () => filterProjects(projects, { chip, query }),
    [projects, chip, query],
  );
  const {
    rows,
    filters: columnFilters,
    inForce: columnFiltered,
    key: columnFilterKey,
    clear: clearColumnFilters,
  } = useLocalGridFilters(searched, columnFilterSpecs);

  // Narrowing the list returns to the first page — staying on page 4 of a filter that now matches
  // two mandates shows an empty grid over a non-empty result — and a list that shrank under the
  // reader, from a refetch, is clamped back onto its last page.
  const { reset: resetPage, clampTo } = paging;
  useEffect(() => {
    resetPage();
  }, [resetPage, chip, query, sort, columnFilterKey]);
  const loaded = !isPending && !isError;
  useEffect(() => {
    if (loaded) clampTo(rows.length);
  }, [clampTo, loaded, rows.length]);

  const openProject = projects.find((p) => p.id === drawer.value) ?? null;
  const filtered = query.trim() !== "" || chip !== DEFAULT_CHIP || columnFiltered;
  const unfilteredCount = useMemo(
    () => filterProjects(projects, { chip: "allstages", query: "" }).length,
    [projects],
  );
  const archivedCount = useMemo(
    () => filterProjects(projects, { chip: "archived", query: "" }).length,
    [projects],
  );
  // Archived is offered only once there is something under it, set apart from the stages it is not one of.
  const chips = useMemo(
    () =>
      CHIPS.filter((candidate) => candidate.key !== "archived" || archivedCount > 0 || chip === "archived").map(
        (candidate) =>
          candidate.key === "archived" ? { ...candidate, count: archivedCount, separated: true } : candidate,
      ),
    [archivedCount, chip],
  );
  const newProjectButton = (
    <Button onClick={() => setModalOpen(true)} size="sm">
      <Icon d={ICONS.plus} size={15} />
      New position
    </Button>
  );

  // While the list is in flight, `projects` is still the [] default — without this gate the
  // "create your first project" empty state flashes before the table arrives.
  if (isPending) {
    return (
      <>
        <PageHeader
          title="Positions"
          subtitle={`workspace ${user?.workspace?.name ?? ""}`}
          action={newProjectButton}
        />
        <TableSkeleton
          columns={["Position", "Stage", "Health", "Team", "Target", "Pipeline"]}
        />
      </>
    );
  }

  // A refused read falls back to the [] default too, and "create your first project" over a 403
  // states as fact that the firm has none. Say what happened instead.
  if (isError) {
    return (
      <>
        <PageHeader
          title="Positions"
          subtitle={`workspace ${user?.workspace?.name ?? ""}`}
        />
        <EmptyState
          icon={<Icon d={ICONS.lock} size={24} />}
          title={positionsWording.text("projectsPage.couldntLoadThePositionsTitle")}
          body={positionsWording.text("projectsPage.youMayNoLongerHave")}
        />
      </>
    );
  }

  const header = (
    <PageHeader
      title="Positions"
      subtitle={`workspace ${user?.workspace?.name ?? ""}`}
      action={clientOnly ? undefined : newProjectButton}
    />
  );

  if (projects.length === 0) {
    if (clientOnly) {
      return (
        <>
          {header}
          <EmptyState
            icon={<Icon d={ICONS.briefcase} size={24} />}
            title={positionsWording.text("projectsPage.noPositionsSharedWithYouTitle")}
            body={
              (vocabulary.positionSharer ?? user?.workspace?.name) != null
                ? positionsWording.text("projectsPage.whenSharesAPositionWith", {
                  positionSharer: vocabulary.positionSharer ?? user?.workspace?.name,
                })
                : positionsWording.text("projectsPage.whenYourSearchFirmShares")
            }
          />
        </>
      );
    }
    // An admin's empty list means the workspace has none; anyone else's only that nobody has seated them yet.
    const startCopy =
      positionsWording.text("projectsPage.aPositionIsOneRole");
    return (
      <>
        {header}
        {workspaceWide ? (
          <EmptyState
            icon={<Icon d={ICONS.briefcase} size={24} />}
            title={positionsWording.text("projectsPage.startYourFirstSearchTitle")}
            body={startCopy}
          />
        ) : (
          <EmptyState
            icon={<Icon d={ICONS.briefcase} size={24} />}
            title={positionsWording.text("projectsPage.youreNotOnAnyPositionTitle")}
            body={positionsWording.text("projectsPage.whenALeadAddsYou")}
          />
        )}
        {modalOpen && (
          <NewProjectModal open onClose={() => setModalOpen(false)} clients={liveClients(clients)} />
        )}
      </>
    );
  }

  return (
    <>
      <PageHeader
        title="Positions"
        subtitle={`${chip === "archived" ? `${rows.length} archived` : countLabel(rows.length, unfilteredCount, filtered)} · workspace ${user?.workspace?.name ?? ""}`}
        action={clientOnly ? undefined : newProjectButton}
      />

      <ListToolbar
          query={query}
          onQueryChange={setQuery}
          onQueryBlur={flushQuery}
          placeholder={`Search ${vocabulary.unitLower} or position…`}
          chips={chips}
          activeChip={chip}
          onChipChange={setChip}
          filter={<GridFilterButton filters={columnFilters} resultLabel={countLabel(rows.length, searched.length, true)} />}
          trailing={
            <ColumnPicker
              columns={HIDEABLE_PROJECT_COLUMNS}
              visibility={columnVisibility}
              defaults={PROJECT_COLUMN_VISIBILITY}
              onChange={setColumnVisibility}
              onResetLayout={() => setLayout(EMPTY_GRID_LAYOUT)}
            />
          }
        />

      {rows.length === 0 ? (
        <ListEmptyState
          archivedCount={archivedCount}
          filtered={filtered}
          onClearFilters={() => {
            clearFilters();
            clearColumnFilters();
          }}
          onShowAllStages={() => setChip("allstages")}
          onShowArchived={() => setChip("archived")}
        />
      ) : (
        <div className="flex flex-col gap-3">
          <ProjectsList
            projects={rows}
            sort={sort}
            onSortChange={setSort}
            columnVisibility={columnVisibility}
            onColumnVisibilityChange={setColumnVisibility}
            layout={layout}
            onLayoutChange={setLayout}
            pagination={paging.pagination}
            onPaginationChange={paging.onPaginationChange}
            emptyMessage={positionsWording.text("projectsPage.noPositionsMatch")}
            onOpen={drawer.open}
            columnFilters={columnFilters}
          />
          <PaginationBar
            page={paging.page}
            size={paging.size}
            totalCount={rows.length}
            onPage={paging.setPage}
            onSize={paging.setSize}
            autoHide
          />
        </div>
      )}

      <ProjectDrawer project={openProject} onClose={drawer.close} />

      {modalOpen && (
        <NewProjectModal open onClose={() => setModalOpen(false)} clients={liveClients(clients)} />
      )}
    </>
  );
}

function ListEmptyState({
  archivedCount,
  filtered,
  onClearFilters,
  onShowAllStages,
  onShowArchived,
}: {
  archivedCount: number;
  filtered: boolean;
  onClearFilters: () => void;
  onShowAllStages: () => void;
  onShowArchived: () => void;
}) {
  if (filtered) {
    return (
      <EmptyState
        icon={<Icon d={ICONS.searchX} size={24} />}
        title={positionsWording.text("projectsPage.noPositionsMatchTitle")}
        body={positionsWording.text("projectsPage.nothingFitsThisSearchAnd")}
      >
        <Button variant="secondary" onClick={onClearFilters}>
          Clear filters
        </Button>
      </EmptyState>
    );
  }
  return (
    <EmptyState
      icon={<Icon d={ICONS.briefcase} size={24} />}
      title={positionsWording.text("projectsPage.noActivePositionsTitle")}
      body={
        archivedCount > 0
          ? positionsWording.text("projectsPage.everyPositionHereIsDelivered")
          : positionsWording.text("projectsPage.everyPositionHereIsDeliveredOr")
      }
    >
      <Button variant="secondary" onClick={onShowAllStages}>
        Show all stages
      </Button>
      {archivedCount > 0 && (
        <Button variant="secondary" onClick={onShowArchived}>
          Show archived ({archivedCount})
        </Button>
      )}
    </EmptyState>
  );
}


/** "3 positions", or under a filter "0 of 3 positions" — so a narrowed list never reads as having none. */
function countLabel(shown: number, total: number, filtered: boolean): string {
  const noun = (filtered ? total : shown) === 1 ? "position" : "positions";
  return filtered ? `${shown} of ${total} ${noun}` : `${shown} ${noun}`;
}

