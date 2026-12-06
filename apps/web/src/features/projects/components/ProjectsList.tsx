import type { ColumnVisibilityState, OnChangeFn, PaginationState } from "@tanstack/react-table";
import { useMemo } from "react";
import { ArchivedPill, CompanyLogo, HealthInline, StagePill } from "../../../components/ui";
import { DataGrid } from "../../../components/ui/DataGrid";
import type { DataGridColumnFilter } from "../../../lib/gridFilters";
import { useDataGridTable } from "../../../lib/useDataGridTable";
import type { GridLayout } from "../../../lib/useGridLayout";
import type { GridSort } from "../../../lib/useGridSort";
import { formatDate } from "../../../lib/format";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import type { Project } from "../api/types";
import {
  leadOf,
  OpenProjectLink,
  PROJECT_COLUMN_PINNING,
  projectColumns,
  projectTableFeatures,
  TeamStack,
  type ProjectSortField,
} from "../lib/projectColumns";
import { isArchived } from "../lib/filtering";
import { projectGroupingFor } from "../lib/grouping";
import { deadlineOf } from "../lib/timeline";
import { positionsWording } from "../wording";

/** The mandate list: the shared grid on a wide screen, a stack of cards below `md`. */
export function ProjectsList({
  projects,
  sort,
  onSortChange,
  columnVisibility,
  onColumnVisibilityChange,
  layout,
  onLayoutChange,
  pagination,
  onPaginationChange,
  emptyMessage,
  onOpen,
  columnFilters,
}: {
  projects: Project[];
  sort: GridSort<ProjectSortField>;
  onSortChange: (sort: GridSort<ProjectSortField>) => void;
  columnVisibility: ColumnVisibilityState;
  onColumnVisibilityChange: OnChangeFn<ColumnVisibilityState>;
  layout: GridLayout;
  onLayoutChange: (layout: GridLayout) => void;
  pagination: PaginationState;
  onPaginationChange: OnChangeFn<PaginationState>;
  emptyMessage: string;
  onOpen: (projectId: string) => void;
  columnFilters?: Record<string, DataGridColumnFilter>;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const grouping = useMemo(() => projectGroupingFor(`No ${vocabulary.unitLower}`), [vocabulary]);
  const table = useDataGridTable<typeof projectTableFeatures, Project, ProjectSortField>({
    features: projectTableFeatures,
    columns: projectColumns,
    data: projects,
    getRowId: (project) => project.id,
    pinning: PROJECT_COLUMN_PINNING,
    sort,
    onSortChange,
    columnVisibility,
    onColumnVisibilityChange,
    layout,
    onLayoutChange,
    pagination,
    onPaginationChange,
  });

  return (
    <DataGrid
      table={table}
      label="Positions"
      fit="content"
      layout={layout}
      onLayoutChange={onLayoutChange}
      // The page answers the pending and refused reads before it renders this.
      loading={false}
      error={false}
      errorMessage={positionsWording.text("projectsList.thatListCouldNotBe")}
      emptyMessage={emptyMessage}
      onRowClick={(project) => onOpen(project.id)}
      groupBy={grouping}
      columnFilters={columnFilters}
      renderCard={(project) => <ProjectCard project={project} onOpen={() => onOpen(project.id)} />}
    />
  );
}

function ProjectCard({ project, onOpen }: { project: Project; onOpen: () => void }) {
  return (
    <div className="overflow-hidden rounded-[10px] border border-u-border-strong bg-u-surface">
      <button
        type="button"
        onClick={onOpen}
        className="flex w-full flex-col gap-2.5 p-3.5 text-left transition hover:bg-u-raised"
      >
        <div className="flex items-start gap-2">
          <div className="min-w-0 flex-1">
            <div className="flex min-w-0 items-center gap-1.5">
              <CompanyLogo name={project.clientName} logo={project.clientLogoUrl} size={18} />
              <span className="truncate font-mono text-[11.5px] font-medium text-u-text3">
                {project.clientName}
              </span>
            </div>
            <div className="mt-0.5 text-[13.5px] font-semibold text-u-text">{project.positionTitle}</div>
          </div>
          {!isArchived(project) && <HealthInline health={project.health} />}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {isArchived(project) ? <ArchivedPill /> : <StagePill stage={project.stage} />}
          <span className="font-mono text-[11px] text-u-text3">
            Lead · {leadOf(project.team)?.fullName ?? "—"}
          </span>
        </div>

        <div className="flex items-center gap-2.5 border-t border-u-border pt-2.5">
          <TeamStack team={project.team} />
          <span className="ml-auto font-mono text-[11px] text-u-text2">
            <b className="font-semibold text-u-text">{project.companies}</b> cos ·{" "}
            <b className="font-semibold text-u-text">{project.candidates}</b> cand
          </span>
          <span className="font-mono text-[11px] text-u-text3">{formatDate(deadlineOf(project))}</span>
        </div>
      </button>
      <div className="flex justify-end border-t border-u-border px-3.5 py-2.5">
        <OpenProjectLink project={project} />
      </div>
    </div>
  );
}
