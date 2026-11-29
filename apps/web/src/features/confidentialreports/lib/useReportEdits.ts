import { useState } from "react";
import type { DraftFieldKey } from "../api/types";
import { isDirty, type EntryEdits, type EntryList, type FieldEdit, type FieldEdits } from "./reportDraft";

/**
 * The review panel's unsaved edits to one draft, and which "Where this came from" lists are open. `attachments` is
 * null until the researcher ticks, unticks or moves one.
 */
export function useReportEdits() {
  const [fields, setFields] = useState<FieldEdits>({});
  const [entries, setEntries] = useState<EntryEdits>({});
  const [attachments, setAttachments] = useState<string[] | null>(null);
  const [openEvidence, setOpenEvidence] = useState<ReadonlySet<string>>(new Set());

  const setField = (key: DraftFieldKey, edit: FieldEdit) => setFields((current) => ({ ...current, [key]: edit }));

  const clearField = (key: DraftFieldKey) =>
    setFields((current) => {
      const next = { ...current };
      delete next[key];
      return next;
    });

  const setEntry = (list: EntryList, index: number, text: string) =>
    setEntries((current) => ({ ...current, [list]: { ...current[list], [index]: text } }));

  const toggleEvidence = (id: string) =>
    setOpenEvidence((current) => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });

  const reset = () => {
    setFields({});
    setEntries({});
    setAttachments(null);
    setOpenEvidence(new Set());
  };

  return {
    fields,
    entries,
    attachments,
    openEvidence,
    dirty: isDirty(fields, entries) || attachments !== null,
    setField,
    clearField,
    setEntry,
    setAttachments,
    toggleEvidence,
    reset,
  };
}
