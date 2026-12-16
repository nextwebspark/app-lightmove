import type { ColumnVisibilityState, OnChangeFn, PaginationState } from "@tanstack/react-table";
import { useMemo } from "react";
import { DataGrid } from "../../../components/ui/DataGrid";
import { useDataGridTable } from "../../../lib/useDataGridTable";
import type { GridLayout } from "../../../lib/useGridLayout";
import type { GridSort } from "../../../lib/useGridSort";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import type { Client } from "../api/types";
import {
  CLIENT_COLUMN_PINNING,
  clientColumnsFor,
  clientTableFeatures,
  RepStack,
  ViewerCell,
  type ClientSortField,
} from "../lib/clientColumns";
import { openPositionsLabel } from "../lib/openPositions";
import { ClientMark } from "./ClientMark";
import { unitsWording } from "../wording";

/** The client registry: the shared grid on a wide screen, a stack of cards below `md`. */
export function ClientsList({
  clients,
  sort,
  onSortChange,
  columnVisibility,
  onColumnVisibilityChange,
  layout,
  onLayoutChange,
  pagination,
  onPaginationChange,
  onOpen,
}: {
  clients: Client[];
  sort: GridSort<ClientSortField>;
  onSortChange: (sort: GridSort<ClientSortField>) => void;
  columnVisibility: ColumnVisibilityState;
  onColumnVisibilityChange: OnChangeFn<ColumnVisibilityState>;
  layout: GridLayout;
  onLayoutChange: (layout: GridLayout) => void;
  pagination: PaginationState;
  onPaginationChange: OnChangeFn<PaginationState>;
  onOpen: (clientId: string) => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const columns = useMemo(() => clientColumnsFor(vocabulary), [vocabulary]);
  const table = useDataGridTable<typeof clientTableFeatures, Client, ClientSortField>({
    features: clientTableFeatures,
    columns,
    data: clients,
    getRowId: (client) => client.id,
    pinning: CLIENT_COLUMN_PINNING,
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
      label={vocabulary.units}
      fit="content"
      layout={layout}
      onLayoutChange={onLayoutChange}
      // The page answers the pending and refused reads before it renders this.
      loading={false}
      error={false}
      errorMessage={unitsWording.text("clientsList.thatListCouldNotBe")}
      emptyMessage={unitsWording.text("clientsList.noMatchClearTheSearch", { unitsLower: vocabulary.unitsLower })}
      onRowClick={(client) => onOpen(client.id)}
      renderCard={(client) => <ClientCard client={client} onOpen={() => onOpen(client.id)} />}
    />
  );
}

function ClientCard({ client, onOpen }: { client: Client; onOpen: () => void }) {
  return (
    <button
      type="button"
      onClick={onOpen}
      className="flex w-full flex-col gap-2.5 rounded-[10px] border border-u-border-strong bg-u-surface p-3.5 text-left transition hover:bg-u-raised"
    >
      <div className="flex items-start gap-2.5">
        <ClientMark name={client.name} logoUrl={client.logoUrl} size={26} />
        <span className="min-w-0 flex-1">
          <span className="block text-[13.5px] font-semibold text-u-text">{client.name}</span>
          <span className="block font-mono text-[11.5px] text-u-text3">
            {openPositionsLabel(client.activeMandates)}
          </span>
        </span>
      </div>

      <div className="flex items-center justify-between gap-2.5 border-t border-u-border pt-2.5">
        <RepStack contacts={client.contacts} />
        <ViewerCell viewers={client.viewers} />
      </div>
    </button>
  );
}
