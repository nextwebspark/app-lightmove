import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useToast } from "../../../components/ui";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { TASKS_KEY_PREFIX } from "../../tasks/api/tasksApi";
import type { NoteCardActions, NoteCardNote, NoteRevision } from "../components/NoteParts";
import { candidatesWording } from "../wording";

/** One drawer's routes to a note, so both drawers' cards behave alike whatever they are keyed under. */
export interface NoteRoutes<N extends NoteCardNote> {
  pin: (noteId: string, pinned: boolean) => Promise<N>;
  revise: (note: N, change: NoteRevision) => Promise<N>;
  remove: (noteId: string) => Promise<void>;
  restore: (noteId: string) => Promise<N>;
}

/**
 * Pin, Edit and Delete for one note card. Delete happens at once and offers Undo: the server keeps the note until
 * the purge, so taking it back is a restore rather than a rewrite. Tasks are refreshed too, since a task set from
 * the note names it only while it exists.
 */
export function useNoteCardActions<N extends NoteCardNote>(
  note: N,
  routes: NoteRoutes<N>,
  refresh: () => void,
): NoteCardActions {
  const toast = useToast();
  const queryClient = useQueryClient();
  const refreshAll = () => {
    refresh();
    void queryClient.invalidateQueries({ queryKey: TASKS_KEY_PREFIX });
  };
  const fail = (error: unknown) => {
    toast.error(messageFor(error));
    // It became a consent answer's proof since it was read: read again, the card draws the lock.
    if (codeOf(error) === "CONSENT_PROOF_LOCKED") refresh();
  };
  const pinning = useMutation({
    mutationFn: () => routes.pin(note.id, !note.pinned),
    onSuccess: refresh,
    onError: fail,
  });
  const revising = useMutation({
    mutationFn: (change: NoteRevision) => routes.revise(note, change),
    onSuccess: refresh,
    onError: fail,
  });
  // Undo runs after this card has left the list, so it is a plain call rather than this card's own mutation.
  const restore = () =>
    routes.restore(note.id).then(() => {
      removing.reset();
      toast(candidatesWording.text("useNoteCardActions.noteRestoredToast"));
      refreshAll();
    }, fail);
  const removing = useMutation({
    mutationFn: () => routes.remove(note.id),
    onSuccess: () => {
      toast.success(candidatesWording.text("useNoteCardActions.noteDeletedToast"), { undo: () => void restore() });
      refreshAll();
    },
    onError: fail,
  });

  return {
    onPin: () => pinning.mutate(),
    onRevise: (change) => revising.mutate(change),
    onRemove: () => removing.mutate(),
    // A deleted card stays on screen until the list refetches; it must not be pressed again meanwhile.
    busy: pinning.isPending || revising.isPending || removing.isPending || removing.isSuccess,
  };
}
