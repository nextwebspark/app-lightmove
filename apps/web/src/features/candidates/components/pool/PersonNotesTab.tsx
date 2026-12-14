import { useMutation, useQueryClient, type UseQueryResult } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { Button, LinesSkeleton, Select, useToast } from "../../../../components/ui";
import { messageFor } from "../../../../lib/errorCodes";
import * as poolApi from "../../api/poolApi";
import type { PersonNote, PersonRecord } from "../../api/types";
import { isContactNote, notePlaceholderOf, PLAIN_NOTE_KIND } from "../../lib/noteKinds";
import { useNoteCardActions } from "../../lib/useNoteCardActions";
import { NoteCard, noteAnchorOf } from "../NoteParts";
import { taskNoteOf, type NoteFocus } from "../PersonSections";
import { NoteEditor } from "../../../notes/components/NoteEditor";
import { NextActionModal, type NextActionTarget } from "../../../tasks/components/NextActionModal";
import { NOTE_MAX_STORED, NOTE_TOO_LONG, withoutMentionTokens } from "../../../tasks/lib/mentions";
import { usePositionTeam } from "../../../tasks/lib/usePositionTeam";
import { invalidateNoteReadsOf } from "../../lib/invalidateNoteReads";
import { candidatesWording } from "../../wording";

/**
 * The Notes tab: a plain note about a position or about the person, and the team's plain notes, pinned first. Calls,
 * LinkedIn and WhatsApp messages and meeting notes are each position's Outreach, and the Activity tab's. Pinning is anyone's;
 * changing or deleting a note is its author's or an admin's.
 */
export function PersonNotesTab({
  person,
  notes,
  focus = null,
}: {
  person: PersonRecord;
  notes: UseQueryResult<PersonNote[]>;
  /** A note to bring into view, such as a consent answer's proof. */
  focus?: NoteFocus | null;
}) {
  const toast = useToast();
  const refresh = useNoteRefresh(person.personId);
  const [about, setAbout] = useState("");
  const [draft, setDraft] = useState("");
  const [nextAction, setNextAction] = useState<NextActionTarget | null>(null);
  const team = usePositionTeam(about || null);
  const mapping = person.positions.find((position) => position.projectId === about) ?? null;

  // Mentions reach one position's team: about another position, or none, whoever was picked is a name again.
  const changeAbout = (projectId: string) => {
    if (projectId !== about) setDraft(withoutMentionTokens(draft));
    setAbout(projectId);
  };

  const body = draft.trim();
  const tooLong = body.length > NOTE_MAX_STORED;
  // The position travels with the save: the select may change before the answer comes back.
  const saving = useMutation({
    mutationFn: (_save: { nextActionOn: typeof mapping }) =>
      poolApi.writePoolNote(person.personId, { kind: PLAIN_NOTE_KIND, body, format: "markdown", projectId: about || null }),
    onSuccess: (note, { nextActionOn }) => {
      setDraft("");
      refresh();
      if (nextActionOn) {
        toast(candidatesWording.text("personNotesTab.noteSavedToast"));
        setNextAction({
          projectId: nextActionOn.projectId,
          candidateId: nextActionOn.candidateId,
          personId: person.personId,
          executiveName: person.fullName,
          note: taskNoteOf(note),
        });
      } else {
        toast(note.projectId
          ? candidatesWording.text("personNotesTab.noteSavedToast")
          : candidatesWording.text("personNotesTab.noteSavedYourTeamSeesToast"));
      }
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const canSave = body.length > 0 && !tooLong && !saving.isPending;
  const save = () => canSave && saving.mutate({ nextActionOn: null });
  const list = (notes.data ?? []).filter((note) => !isContactNote(note.kind));
  // Logged calls, meetings and LinkedIn or WhatsApp messages stay readable here whatever positions the person is on: one about a
  // position they have left, or written before Notes became plain, shows on no position's Outreach.
  const contactLog = (notes.data ?? []).filter((note) => isContactNote(note.kind));
  const loaded = notes.isSuccess;

  useEffect(() => {
    if (!focus || !loaded) return;
    const card = document.getElementById(noteAnchorOf(focus.noteId));
    card?.scrollIntoView({ block: "center", behavior: "smooth" });
    card?.focus({ preventScroll: true });
  }, [focus, loaded]);

  return (
    <div className="flex flex-col gap-3">
      <div className="rounded-[8px] border border-u-border p-2.5">
        <NoteEditor
          value={draft}
          format="markdown"
          onChange={setDraft}
          teammates={about ? team.teammates : null}
          ariaLabel="New note"
          placeholder={notePlaceholderOf(PLAIN_NOTE_KIND)}
          onSubmit={save}
          submitLabel="Save note"
          canSubmit={canSave}
          expandTitle="New note"
          footer={
            <>
              {tooLong && (
                <p role="alert" className="mb-2 text-meta text-u-offlimits">
                  {NOTE_TOO_LONG}
                </p>
              )}
              <div className="flex items-center gap-2">
                <Select
                  aria-label="Position this note is about"
                  value={about}
                  onChange={(event) => changeAbout(event.target.value)}
                  className="w-auto min-w-0 flex-1 py-1 text-[12.5px]"
                >
                  <option value="">No position — about the person</option>
                  {person.positions.map((position) => (
                    <option key={position.projectId} value={position.projectId}>
                      {position.positionTitle ?? "A position"}
                    </option>
                  ))}
                </Select>
                {mapping && (
                  <Button
                    size="xs"
                    variant="secondary"
                    disabled={!canSave}
                    loading={saving.isPending && saving.variables.nextActionOn !== null}
                    onClick={() => saving.mutate({ nextActionOn: mapping })}
                  >
                    Save & set next action
                  </Button>
                )}
                <Button
                  size="xs"
                  disabled={!canSave}
                  loading={saving.isPending && saving.variables.nextActionOn === null}
                  onClick={() => saving.mutate({ nextActionOn: null })}
                >
                  Save note
                </Button>
              </div>
            </>
          }
        />
      </div>

      {notes.isError ? (
        <p className="text-[13px] text-u-text3">{messageFor(notes.error)}</p>
      ) : notes.isPending ? (
        <LinesSkeleton />
      ) : list.length === 0 ? (
        <p className="text-[13px]/[1.6] text-u-text3">{candidatesWording.text("personNotesTab.noNotesYetWhatYou")}</p>
      ) : (
        <ul className="flex flex-col gap-2">
          {list.map((note) => (
            <PoolNoteCard key={note.id} personId={person.personId} note={note} flashAt={flashOf(focus, note)} />
          ))}
        </ul>
      )}
      {contactLog.length > 0 && (
        <section aria-label="Calls, meetings and messages" className="flex flex-col gap-2 border-t border-u-border pt-3">
          <h3 className="type-micro-label text-u-text3">Calls, meetings and messages</h3>
          <ul className="flex flex-col gap-2">
            {contactLog.map((note) => (
              <PoolNoteCard key={note.id} personId={person.personId} note={note} flashAt={flashOf(focus, note)} />
            ))}
          </ul>
        </section>
      )}
      <NextActionModal target={nextAction} onClose={() => setNextAction(null)} />
    </div>
  );
}

function flashOf(focus: NoteFocus | null, note: PersonNote): number | null {
  return focus?.noteId === note.id ? focus.at : null;
}

function PoolNoteCard({ personId, note, flashAt }: { personId: string; note: PersonNote; flashAt: number | null }) {
  const actions = useNoteCardActions(
    note,
    {
      pin: (noteId, pinned) => poolApi.pinPoolNote(personId, noteId, pinned),
      revise: (current, change) =>
        poolApi.revisePoolNote(personId, current.id, {
          kind: current.kind,
          format: "markdown",
          projectId: current.projectId,
          ...change,
        }),
      remove: (noteId) => poolApi.removePoolNote(personId, noteId),
      restore: (noteId) => poolApi.restorePoolNote(personId, noteId),
    },
    useNoteRefresh(personId),
  );
  const team = usePositionTeam(note.projectId);
  return (
    <NoteCard
      note={note}
      actions={actions}
      teammates={note.projectId ? team.teammates : null}
      flashAt={flashAt}
      takesOutcome
    />
  );
}

/** A note changes the notes, the timeline, the feed and, through Last call, every position's conversation. */
function useNoteRefresh(personId: string) {
  const queryClient = useQueryClient();
  return () => {
    invalidateNoteReadsOf(queryClient, { personId });
  };
}
