import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { NotFoundPage } from "../../../../app/NotFoundPage";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { FormError, LinesSkeleton } from "../../../../components/ui";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { PlatformTwoFactorRequired } from "../../components/PlatformTwoFactorRequired";
import { usePlatformPageCrumb } from "../../platformCrumb";
import * as migrationApi from "../api/migrationApi";
import { CheckStep } from "../components/CheckStep";
import { MapStep } from "../components/MapStep";
import { MigrationStepper } from "../components/MigrationStepper";
import { StagePill } from "../components/StagePill";
import { UploadStep } from "../components/UploadStep";
import { currentStepOf, isBeingChecked, MIGRATIONS_PATH, sourceLabel, stepIndex, type StepKey } from "../lib/migrationLabels";

/** How often a page waiting on a check asks again. */
const CHECK_POLL_MS = 5000;

/** One migration (`Platform.dc.html`, `migrationsState=migration`): its facts and its steps. */
export default function MigrationPage() {
  const { migrationId = "" } = useParams();
  const [openStep, setOpenStep] = useState<StepKey | null>(null);
  const query = useQuery({
    queryKey: migrationApi.MIGRATION_KEY(migrationId),
    queryFn: ({ signal }) => migrationApi.getMigration(migrationId, signal),
    refetchInterval: (state) => (state.state.data && isBeingChecked(state.state.data) ? CHECK_POLL_MS : false),
  });
  const migration = query.data;
  usePlatformPageCrumb(migration ? `${migration.firmName} · ${migration.ref}` : null);

  if (codeOf(query.error) === "PLATFORM_TWO_FACTOR_REQUIRED") return <PlatformTwoFactorRequired />;
  if (query.isPending) return <LinesSkeleton lines={6} />;
  if (codeOf(query.error) === "NOT_FOUND") return <NotFoundPage />;
  if (query.isError || !migration) return <FormError message={messageFor(query.error)} />;

  const reached = currentStepOf(migration);
  // A step opened earlier that the migration no longer reaches (its file was uploaded again) gives way to where it is.
  const step = openStep && stepIndex(openStep) <= stepIndex(reached) ? openStep : reached;
  const facts: [string, string][] = [
    ["Label", migration.label],
    ["Sandbox", migration.sandboxName ?? "—"],
    ["Loads into", migration.firmName],
    ["Run by", migration.createdByName ?? "Former member"],
  ];

  return (
    <div>
      <Link
        to={MIGRATIONS_PATH}
        className="mb-3.5 inline-flex items-center gap-1.5 text-note font-medium text-u-accent hover:underline"
      >
        <Icon d={ICONS.arrowLeft} size={13} />
        Migrations
      </Link>
      <div className="flex flex-wrap items-center gap-2.5">
        <h1 className="text-title font-semibold">
          {migration.firmName} · {sourceLabel(migration.source)}
        </h1>
        <span className="rounded-full border border-u-border-strong px-2 py-0.5 font-mono text-xs text-u-text3">
          {migration.ref}
        </span>
        <StagePill migration={migration} />
      </div>
      <div className="mt-2 flex flex-wrap gap-x-[18px] gap-y-1.5">
        {facts.map(([label, value]) => (
          <span key={label} className="text-xs text-u-text3">
            {label} <span className="text-u-text2">{value}</span>
          </span>
        ))}
      </div>

      <MigrationStepper reached={reached} open={step} onOpen={setOpenStep} />

      {step === "upload" && (
        <UploadStep migration={migration} onCheck={() => {
          setOpenStep("check");
          void query.refetch();
        }} />
      )}
      {step === "check" && <CheckStep migration={migration} onMap={() => setOpenStep("map")} />}
      {step === "map" && <MapStep migration={migration} />}
    </div>
  );
}
