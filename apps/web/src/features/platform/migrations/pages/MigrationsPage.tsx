import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { PageHeader } from "../../../../components/layout/PageHeader";
import { Button, FormError, LinesSkeleton } from "../../../../components/ui";
import { cn } from "../../../../lib/cn";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { PlatformTwoFactorRequired } from "../../components/PlatformTwoFactorRequired";
import * as migrationApi from "../api/migrationApi";
import type { Migration } from "../api/types";
import { NewMigrationDialog } from "../components/NewMigrationDialog";
import { StagePill } from "../components/StagePill";
import { lastStepAt, migrationPath, recordsSummary, sourceLabel } from "../lib/migrationLabels";

const ROW_GRID =
  "grid min-w-[860px] grid-cols-[minmax(200px,1.6fr)_minmax(100px,.7fr)_minmax(150px,1fr)_minmax(190px,1.3fr)_minmax(140px,1fr)_90px] items-center gap-3 px-4";

/** Platform → Migrations (`Platform.dc.html`, `migrations`): every firm's migration and where it is. */
export default function MigrationsPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [isCreating, setCreating] = useState(false);

  const { data: migrations, isPending, isError, error } = useQuery({
    queryKey: migrationApi.MIGRATIONS_KEY,
    queryFn: ({ signal }) => migrationApi.listMigrations(signal),
  });

  if (codeOf(error) === "PLATFORM_TWO_FACTOR_REQUIRED") return <PlatformTwoFactorRequired />;

  return (
    <div>
      <PageHeader
        title="Migrations"
        subtitle="A firm's data brought in from Bullhorn, Invenias, Clockwork, Ezekia, Thrive or a spreadsheet. Each one runs into a sandbox first, and reaches the firm's workspace only after the firm signs off and allows it."
        action={
          <Button size="sm" className="whitespace-nowrap" onClick={() => setCreating(true)}>
            <Icon d={ICONS.plus} size={14} />
            New migration
          </Button>
        }
      />

      {isPending ? (
        <LinesSkeleton lines={6} />
      ) : isError ? (
        <FormError message={messageFor(error)} />
      ) : migrations.length === 0 ? (
        <div className="rounded-lg border border-dashed border-u-border-strong px-4 py-10 text-center">
          <div className="text-body font-semibold text-u-text">No migrations yet</div>
          <div className="mt-1.5 font-mono text-note text-u-text3">
            Start one when a firm sends its export: a bundle from an extractor, or a workbook.
          </div>
        </div>
      ) : (
        <div className="overflow-hidden rounded-lg border border-u-border-strong bg-u-surface">
          <div role="table" aria-label="Migrations" className="overflow-x-auto">
            <div role="row" className={cn(ROW_GRID, "border-b border-u-border-strong bg-u-sunken py-2.5")}>
              {["Firm", "From", "Where it is", "Records", "Last step", ""].map((heading, index) => (
                <span key={index} role="columnheader" className="type-micro-label font-mono text-u-text3">
                  {heading}
                </span>
              ))}
            </div>
            {migrations.map((migration) => (
              <MigrationRow
                key={migration.id}
                migration={migration}
                onOpen={() => navigate(migrationPath(migration.id))}
              />
            ))}
          </div>
        </div>
      )}

      {isCreating && (
        <NewMigrationDialog
          onClose={() => setCreating(false)}
          onCreated={(migration) => {
            setCreating(false);
            void queryClient.invalidateQueries({ queryKey: migrationApi.MIGRATIONS_KEY });
            navigate(migrationPath(migration.id));
          }}
        />
      )}
    </div>
  );
}

function MigrationRow({ migration, onOpen }: { migration: Migration; onOpen: () => void }) {
  return (
    <div
      role="row"
      // A mouse convenience only: the firm's link is the row's keyboard-reachable way in.
      onClick={onOpen}
      className={cn(ROW_GRID, "cursor-pointer border-b border-u-border py-[11px] last:border-b-0 hover:bg-u-sunken")}
    >
      <span role="cell" className="block min-w-0">
        <Link
          to={migrationPath(migration.id)}
          // The row would navigate again on the bubbled click, pushing a second history entry.
          onClick={(event) => event.stopPropagation()}
          className="block truncate text-body font-semibold text-u-text hover:underline"
        >
          {migration.firmName}
        </Link>
        <span className="mt-0.5 block truncate font-mono text-xs text-u-text3">
          {migration.ref} · {migration.label}
        </span>
      </span>
      <span role="cell" className="truncate text-body text-u-text2">
        {sourceLabel(migration.source)}
      </span>
      <span role="cell" className="block min-w-0">
        <StagePill migration={migration} />
      </span>
      <span role="cell" className="truncate text-body text-u-text2">
        {recordsSummary(migration)}
      </span>
      <span role="cell" className="block min-w-0">
        <span className="block truncate text-body text-u-text2">{migration.lastStepByName ?? "Former member"}</span>
        <span className="mt-0.5 block text-xs text-u-text3">{lastStepAt(migration)}</span>
      </span>
      <span role="cell" className="flex justify-end">
        <span className="rounded-md border border-u-border-strong px-2.5 py-1 text-xs font-medium text-u-text2">Open</span>
      </span>
    </div>
  );
}
