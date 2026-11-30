import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { z } from "zod";
import { Button, Field, FormError, Input, Modal, Select } from "../../../../components/ui";
import { FacetCombobox } from "../../../../components/ui/FacetCombobox";
import { messageFor } from "../../../../lib/errorCodes";
import { fieldErrorsFrom } from "../../../../lib/formErrors";
import * as migrationApi from "../api/migrationApi";
import type { Migration, MigrationSource } from "../api/types";
import { LABEL_LIMIT, SOURCES } from "../lib/migrationLabels";

const migrationSchema = z.object({
  firmWorkspaceId: z.string().min(1, "Choose the firm's workspace"),
  source: z.enum(SOURCES.map((option) => option.value) as [MigrationSource, ...MigrationSource[]]),
  label: z.string().trim().min(1, "Required").max(LABEL_LIMIT, `At most ${LABEL_LIMIT} characters`),
});
type MigrationValues = z.infer<typeof migrationSchema>;

/**
 * New migration (`PlatformDialogs.dc.html`, `migrationNew`): the firm, where its data comes from, and a label. A
 * sandbox workspace is made with it; nobody from Uncava joins the firm's.
 */
export function NewMigrationDialog({
  onClose,
  onCreated,
}: {
  onClose: () => void;
  onCreated: (migration: Migration) => void;
}) {
  const [formError, setFormError] = useState<string | null>(null);
  const firms = useQuery({
    queryKey: migrationApi.MIGRATION_FIRMS_KEY,
    queryFn: ({ signal }) => migrationApi.listFirms(signal),
  });
  const {
    register,
    control,
    handleSubmit,
    setError,
    watch,
    formState: { errors },
  } = useForm<MigrationValues>({
    resolver: zodResolver(migrationSchema),
    defaultValues: { firmWorkspaceId: "", source: "BULLHORN", label: "" },
  });
  const isBlank = !watch("firmWorkspaceId") || !watch("label").trim();

  const create = useMutation({
    mutationFn: (migration: MigrationValues) => migrationApi.createMigration(migration),
    onSuccess: onCreated,
    onError: (error) => {
      const { fields, formMessage } = fieldErrorsFrom<"label">(error, { label: "label" });
      if (fields.label) setError("label", { type: "server", message: fields.label });
      setFormError(formMessage);
    },
  });

  const submit = handleSubmit((migration) => {
    setFormError(null);
    create.mutate({ ...migration, label: migration.label.trim() });
  });

  const firmOptions = (firms.data ?? []).map((firm) => ({ value: firm.id, label: firm.name, aliases: [firm.slug] }));

  return (
    <Modal
      open
      onClose={onClose}
      onSubmit={() => void submit()}
      title="New migration"
      subtitle="For a firm moving to Uncava from another system. A sandbox workspace is made with it, for the dry run and the firm's review."
      footer={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" loading={create.isPending} disabled={isBlank}>
            Create
          </Button>
        </>
      }
    >
      <FormError message={formError ?? (firms.isError ? messageFor(firms.error) : null)} />
      <Field label="Firm" error={errors.firmWorkspaceId?.message} hint="The workspace the data goes into when it goes live">
        <Controller
          control={control}
          name="firmWorkspaceId"
          render={({ field }) => (
            <FacetCombobox
              listId="migration-firm"
              noun="workspaces"
              value={field.value}
              options={firmOptions}
              invalid={!!errors.firmWorkspaceId}
              onChange={field.onChange}
            />
          )}
        />
      </Field>
      <div className="grid grid-cols-1 gap-x-3.5 md:grid-cols-2">
        <Field label="Coming from">
          <Select {...register("source")}>
            {SOURCES.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Label" error={errors.label?.message}>
          <Input maxLength={LABEL_LIMIT} invalid={!!errors.label} {...register("label")} />
        </Field>
      </div>
      <div className="mt-1 rounded-lg border border-u-border bg-u-raised px-3 py-2.5 text-note text-u-text2">
        Nobody from Uncava joins the firm's workspace. The data reaches it only after the firm signs off the sandbox and
        one of its admins allows the load.
      </div>
    </Modal>
  );
}
