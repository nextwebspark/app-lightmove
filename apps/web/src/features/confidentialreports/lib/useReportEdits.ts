import { useState } from "react";
import type { DraftFieldKey } from "../api/types";
import { isDirty, type EntryEdits, type EntryList, type FieldEdit, type FieldEdits } from "./reportDraft";
import { NO_WRITTEN_EDITS, type WrittenEdits } from "./writtenParts";

/**
 * The review panel's unsaved edits to one draft, its written parts included, and which "Where this came from" lists
 * are open. `attachments` is null until the researcher ticks, unticks or moves one.
 */
export function useReportEdits() {
  const [fields, setFields] = useState<FieldEdits>({});
  const [entries, setEntries] = useState<EntryEdits>({});
  const [attachments, setAttachments] = useState<string[] | null>(null);
  const [written, setWrittenEdits] = useState<WrittenEdits>(NO_WRITTEN_EDITS);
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

  const setWritten = (tag: string, value: string) =>
    setWrittenEdits((current) => ({ ...current, top: { ...current.top, [tag]: value } }));

  const setEntryWritten = (list: EntryList, index: number, key: string, value: string) =>
    setWrittenEdits((current) => ({
      ...current,
      entries: {
        ...current.entries,
        [list]: { ...current.entries[list], [index]: { ...current.entries[list]?.[index], [key]: value } },
      },
    }));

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
    setWrittenEdits(NO_WRITTEN_EDITS);
    setOpenEvidence(new Set());
  };

  return {
    fields,
    entries,
    attachments,
    written,
    openEvidence,
    dirty: isDirty(fields, entries, written) || attachments !== null,
    setField,
    clearField,
    setEntry,
    setAttachments,
    setWritten,
    setEntryWritten,
    toggleEvidence,
    reset,
  };
}
