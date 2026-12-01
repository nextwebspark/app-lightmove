import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, FormError } from "../../../../components/ui";
import { FileDropzone } from "../../../../components/ui/FileDropzone";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import * as migrationApi from "../api/migrationApi";
import type { Migration } from "../api/types";
import { fileFacts, isBeingChecked } from "../lib/migrationLabels";
import { uploadBundle } from "../lib/uploadBundle";

/** Upload (`PlatformMigrations.dc.html`, `upload`): the firm's export, sent in parts, then checked. */
export function UploadStep({ migration, onCheck }: { migration: Migration; onCheck: () => void }) {
  const queryClient = useQueryClient();
  const [progress, setProgress] = useState<{ sent: number; of: number } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const upload = useMutation({
    mutationFn: (file: File) => uploadBundle(migration.id, file, (sent, of) => setProgress({ sent, of })),
    onSuccess: () => {
      setProgress(null);
      void queryClient.invalidateQueries({ queryKey: migrationApi.MIGRATIONS_KEY });
      onCheck();
    },
    onError: (failure) => {
      setProgress(null);
      // The code dialog was closed without a code: nothing was sent, and saying so again adds nothing.
      setError(codeOf(failure) === "PLATFORM_STEP_UP_REQUIRED" ? null : messageFor(failure));
      void queryClient.invalidateQueries({ queryKey: migrationApi.MIGRATIONS_KEY });
    },
  });
  const hasArrived = migration.bundleState !== "NONE" && migration.bundleState !== "UPLOADING";

  return (
    <div className="flex flex-col gap-3.5">
      <FormError message={error} />
      <FileDropzone
        accept=".zip,application/zip"
        label="Choose the firm's export"
        title="Drop the firm's export here"
        hint="A migration bundle from an extractor (.zip)"
        disabled={upload.isPending || isBeingChecked(migration)}
        onFile={(file) => {
          setError(null);
          upload.mutate(file);
        }}
      />
      {progress && (
        <div role="status" className="rounded-lg border border-u-border-strong bg-u-surface px-[18px] py-3.5">
          <div className="text-body font-semibold">Uploading {progress.sent} of {progress.of} parts</div>
          <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-u-raised">
            <div
              className="h-full bg-u-accent transition-[width]"
              style={{ width: `${progress.of === 0 ? 0 : Math.round((progress.sent / progress.of) * 100)}%` }}
            />
          </div>
        </div>
      )}
      {hasArrived && !upload.isPending && migration.bundleFileName && (
        <div className="flex flex-wrap items-center gap-3 rounded-lg border border-u-border-strong bg-u-surface px-[18px] py-3.5">
          <span className="flex-none text-u-text3">
            <Icon d={ICONS.archive} size={18} />
          </span>
          <div className="min-w-0 flex-1">
            <div className="truncate text-body font-semibold">{migration.bundleFileName}</div>
            <div className="text-xs text-u-text3">{fileFacts(migration)}</div>
          </div>
          <Button size="sm" onClick={onCheck}>
            Check it
          </Button>
        </div>
      )}
      <p className="font-mono text-xs text-u-text3">
        The file is kept encrypted for this migration and deleted 30 days after it goes live. Nobody outside Uncava's
        migration team can open it.
      </p>
    </div>
  );
}
