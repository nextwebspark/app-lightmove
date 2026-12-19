import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Input, Select } from "../../../components/ui";
import { Modal } from "../../../components/ui/Modal";
import { useToast } from "../../../components/ui/Toast";
import { messageFor } from "../../../lib/errorCodes";
import * as customColumnsApi from "../../customcolumns/api/customColumnsApi";
import { useDeleteCustomColumn } from "../../customcolumns/lib/useDeleteCustomColumn";
import type {
  CustomColumn,
  CustomColumnTarget,
  CustomColumnType,
} from "../../customcolumns/api/types";
import { companiesWording } from "../wording";

const TYPE_LABELS: Record<CustomColumnType, string> = {
  text: "Text",
  number: "Number",
  date: "Date",
  boolean: "Yes / no",
};

const TARGET_LABELS: Record<CustomColumnTarget, string> = {
  company: "Company",
  candidate: "Person",
};

const LABEL = "font-mono text-[10px] font-semibold uppercase tracking-[0.12em] text-u-text3";

const ROW_BUTTON =
  "rounded-[7px] border border-u-border-strong px-2 py-[5px] text-[11.5px] font-medium transition disabled:opacity-50";

/**
 * The mandate's own grid columns: rename, retype, move, hide or remove. Hide keeps values; remove drops the
 * definition but leaves the values, so re-adding the name restores them — hence no confirmation.
 */
export function ManageColumnsDialog({
  open,
  projectId,
  columns,
  onClose,
  initialRenameId,
}: {
  open: boolean;
  projectId: string;
  columns: readonly CustomColumn[];
  onClose: () => void;
  /** Opens already renaming this column — the header menu's "Edit field", landing here rather than a
   *  second, smaller editor because rename/hide/remove/reorder are one mental model, not four. */
  initialRenameId?: string;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [newLabel, setNewLabel] = useState("");
  const [newTarget, setNewTarget] = useState<CustomColumnTarget>("candidate");
  const [newType, setNewType] = useState<CustomColumnType>("text");
  const [renaming, setRenaming] = useState<{ id: string; label: string } | null>(null);

  useEffect(() => {
    if (!open || !initialRenameId) return;
    const column = columns.find((entry) => entry.id === initialRenameId);
    if (column) setRenaming({ id: column.id, label: column.label });
    // Only the transition to open matters — `columns` changing under an already-open dialog must not
    // yank the rename field back to this one.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, initialRenameId]);

  const refresh = () =>
    void queryClient.invalidateQueries({
      queryKey: customColumnsApi.CUSTOM_COLUMNS_KEY(projectId),
    });

  const define = useMutation({
    mutationFn: () =>
      customColumnsApi.defineCustomColumn(projectId, {
        target: newTarget,
        label: newLabel.trim(),
        dataType: newType,
      }),
    onSuccess: (column) => {
      refresh();
      setNewLabel("");
      toast(companiesWording.text("manageColumnsDialog.addedToTheGridToast", { label: column.label }));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const update = useMutation({
    mutationFn: ({ id, ...payload }: { id: string; label?: string; hidden?: boolean }) =>
      customColumnsApi.updateCustomColumn(projectId, id, payload),
    onSuccess: () => {
      refresh();
      setRenaming(null);
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const reorder = useMutation({
    mutationFn: (columnIds: string[]) => customColumnsApi.reorderCustomColumns(projectId, columnIds),
    onSuccess: refresh,
    onError: (error) => toast.error(messageFor(error)),
  });

  const remove = useDeleteCustomColumn(projectId);

  /**
   * Moves one column and sends the whole resulting order. Scoped to its own grid, because the two
   * halves are ordered independently and the server refuses a request mixing them.
   */
  const move = (column: CustomColumn, offset: number) => {
    const siblings = columns.filter((other) => other.target === column.target);
    const from = siblings.findIndex((other) => other.id === column.id);
    const to = from + offset;
    if (from < 0 || to < 0 || to >= siblings.length) return;
    const next = [...siblings];
    const [moved] = next.splice(from, 1);
    next.splice(to, 0, moved);
    reorder.mutate(next.map((other) => other.id));
  };

  return (
    <Modal open={open} onClose={onClose} title="Columns on this mandate" className="md:w-[620px]">
      <div className="flex flex-col gap-4">
        {columns.length === 0 ? (
          <p className="font-sans text-[13px] text-u-text3">
            {companiesWording.text("manageColumnsDialog.thisMandateHasOnlyThe")}
          </p>
        ) : (
          <ul className="flex flex-col rounded-lg border border-u-border">
            {columns.map((column) => (
              <li
                key={column.id}
                className="flex flex-wrap items-center gap-2 border-b border-u-border px-2.5 py-2 last:border-b-0"
              >
                {renaming?.id === column.id ? (
                  <Input
                    autoFocus
                    aria-label={`New name for ${column.label}`}
                    value={renaming.label}
                    onChange={(event) => setRenaming({ id: column.id, label: event.target.value })}
                    onKeyDown={(event) => {
                      if (event.key === "Enter") {
                        update.mutate({ id: column.id, label: renaming.label.trim() });
                      }
                      // Stopped so the key that leaves a rename does not also close the dialog.
                      if (event.key === "Escape") {
                        event.stopPropagation();
                        setRenaming(null);
                      }
                    }}
                    onBlur={() => setRenaming(null)}
                    className="min-w-[160px] flex-1"
                  />
                ) : (
                  <span className="min-w-0 flex-1">
                    <span
                      className={`block truncate font-sans text-[13px] ${
                        column.hidden ? "text-u-text3 line-through" : "text-u-text"
                      }`}
                    >
                      {column.label}
                    </span>
                    <span className="mt-px block font-mono text-[11px] text-u-text3">
                      {TARGET_LABELS[column.target]} · {TYPE_LABELS[column.dataType]}
                    </span>
                  </span>
                )}

                <span className="flex flex-none gap-1.5">
                  <button
                    type="button"
                    aria-label={`Move ${column.label} earlier`}
                    onClick={() => move(column, -1)}
                    disabled={reorder.isPending}
                    className={`${ROW_BUTTON} text-u-text2 hover:border-u-text3 hover:text-u-text`}
                  >
                    <Icon d={ICONS.chevronDown} size={13} className="rotate-180" />
                  </button>
                  <button
                    type="button"
                    aria-label={`Move ${column.label} later`}
                    onClick={() => move(column, 1)}
                    disabled={reorder.isPending}
                    className={`${ROW_BUTTON} text-u-text2 hover:border-u-text3 hover:text-u-text`}
                  >
                    <Icon d={ICONS.chevronDown} size={13} />
                  </button>
                  <button
                    type="button"
                    onClick={() => setRenaming({ id: column.id, label: column.label })}
                    className={`${ROW_BUTTON} text-u-text2 hover:border-u-text3 hover:text-u-text`}
                  >
                    Rename
                  </button>
                  <button
                    type="button"
                    onClick={() => update.mutate({ id: column.id, hidden: !column.hidden })}
                    disabled={update.isPending}
                    className={`${ROW_BUTTON} text-u-text2 hover:border-u-text3 hover:text-u-text`}
                  >
                    {column.hidden ? "Show" : "Hide"}
                  </button>
                  <button
                    type="button"
                    onClick={() => remove.mutate(column)}
                    disabled={remove.isPending}
                    className={`${ROW_BUTTON} text-u-offlimits hover:border-u-offlimits`}
                  >
                    Remove
                  </button>
                </span>
              </li>
            ))}
          </ul>
        )}

        <div className="rounded-lg border border-u-border p-2.5">
          <p className={`mb-2 ${LABEL}`}>Add a column</p>
          <div className="flex flex-wrap gap-2">
            <Input
              aria-label="New column name"
              placeholder="e.g. Ethnicity"
              value={newLabel}
              onChange={(event) => setNewLabel(event.target.value)}
              className="min-w-[160px] flex-1"
            />
            <Select
              aria-label="What the new column is about"
              value={newTarget}
              onChange={(event) => setNewTarget(event.target.value as CustomColumnTarget)}
              className="w-auto flex-none"
            >
              <option value="candidate">About the person</option>
              <option value="company">About the company</option>
            </Select>
            <Select
              aria-label="Kind of value in the new column"
              value={newType}
              onChange={(event) => setNewType(event.target.value as CustomColumnType)}
              className="w-auto flex-none"
            >
              {(Object.keys(TYPE_LABELS) as CustomColumnType[]).map((type) => (
                <option key={type} value={type}>
                  {TYPE_LABELS[type]}
                </option>
              ))}
            </Select>
            <Button
              onClick={() => define.mutate()}
              loading={define.isPending}
              disabled={newLabel.trim().length === 0}
              className="flex-none"
            >
              Add
            </Button>
          </div>
        </div>

        <div className="flex justify-end">
          <Button variant="secondary" onClick={onClose}>
            Done
          </Button>
        </div>
      </div>
    </Modal>
  );
}
