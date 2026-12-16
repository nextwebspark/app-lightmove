import { useQuery } from "@tanstack/react-query";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Avatar } from "../../../../components/ui/Avatar";
import { cn } from "../../../../lib/cn";
import { formatInstantTime, formatShortDate } from "../../../../lib/datetime";
import { NoteText } from "../../../notes/components/NoteText";
import * as personCrmApi from "../../api/personCrmApi";
import * as poolApi from "../../api/poolApi";
import type { ActivityScope } from "../../lib/activityPresentation";
import { CONSENT_PROOF_TAGS } from "../../lib/consentChoice";
import { happenedAtOf, noteKindLabel } from "../../lib/noteKinds";
import { NoteKindMark } from "../NoteKindMark";
import { ConsentChip } from "./ConsentChip";
import { candidatesWording } from "../../wording";

/**
 * The note proving a consent answer, read in place under what it proves (`CandidatesConsentDialogs.dc.html`): how and when,
 * who recorded it, the note, and the lock. A long note scrolls inside, so the proof never stretches its host.
 */
export function ConsentProof({
  scope,
  noteId,
  showsAnswer = false,
  framed = false,
  id,
  className,
}: {
  /** Whose notes hold it: the drawer reads the same, so this is the cache. */
  scope: ActivityScope;
  noteId: string;
  showsAnswer?: boolean;
  framed?: boolean;
  id?: string;
  className?: string;
}) {
  const notes = useQuery({
    queryKey:
      scope.kind === "position"
        ? personCrmApi.PERSON_NOTES_KEY(scope.projectId, scope.candidateId)
        : poolApi.POOL_NOTES_KEY(scope.personId),
    queryFn: ({ signal }) =>
      scope.kind === "position"
        ? personCrmApi.getPersonNotes(scope.projectId, scope.candidateId, signal)
        : poolApi.getPoolNotes(scope.personId, signal),
  });
  const note = notes.data?.find((candidate) => candidate.id === noteId);
  const frame = framed && "rounded-u-card border border-u-border bg-u-surface px-4 py-3.5";

  if (!note) {
    return (
      <p id={id} role="status" className={cn(frame, "text-note text-u-text3", className)}>
        {notes.isPending ? candidatesWording.text("consentProof.loadingTheProof") : candidatesWording.text("consentProof.thisProofIsNoLonger")}
      </p>
    );
  }
  const tag = note.consentProof ? CONSENT_PROOF_TAGS[note.consentProof] : null;
  const author = note.authorName ?? "Someone";
  return (
    <section id={id} aria-label="Proof of consent" className={cn(frame, "flex flex-col gap-2.5", className)}>
      {showsAnswer && tag && <ConsentChip kind={tag.kind} label={tag.label} size="sm" className="self-start" />}
      <div className="flex flex-wrap items-center gap-x-3.5 gap-y-1.5 text-note text-u-text2">
        <span className="flex items-center gap-1.5 font-medium text-u-text">
          <NoteKindMark kind={note.kind} size={12} />
          {noteKindLabel(note.kind)} ·{" "}
          <time dateTime={happenedAtOf(note)}>{shortDateTime(happenedAtOf(note))}</time>
        </span>
        <span className="flex items-center gap-1.5 text-u-text3">
          <Avatar id={note.authorUserId} name={author} src={note.authorAvatarUrl} size="xs" />
          Recorded by {author}
        </span>
      </div>
      {note.body.trim() ? (
        <div className="max-h-64 overflow-y-auto overscroll-contain">
          <NoteText body={note.body} format={note.format} className="text-body leading-[1.6] text-u-text2" />
        </div>
      ) : (
        <p className="text-note text-u-text3">{candidatesWording.text("consentProof.noWordsWereWrittenWith")}</p>
      )}
      {note.lockedAsConsentProof && (
        <span className="flex items-center gap-1.5 text-meta text-u-text3">
          <Icon d={ICONS.lock} size={12} />
          {candidatesWording.text("consentProof.lockedWhileTheAnswerStands")}
        </span>
      )}
    </section>
  );
}

/** "See proof" opening the proof in place, and "Hide proof" folding it again. */
export function ProofToggle({
  open,
  onToggle,
  controls,
  className,
}: {
  open: boolean;
  onToggle: () => void;
  /** The id of the proof it opens, once drawn. */
  controls: string;
  className?: string;
}) {
  return (
    <button
      type="button"
      aria-expanded={open}
      aria-controls={open ? controls : undefined}
      onClick={onToggle}
      className={cn(
        "flex flex-none items-center gap-1 text-note font-semibold text-u-accent hover:underline",
        className,
      )}
    >
      {open ? "Hide proof" : "See proof"}
      <Icon d={ICONS.chevronDown} size={12} className={cn("transition-transform", open && "rotate-180")} />
    </button>
  );
}

/** "6 Dec, 17:56": as the popup's answer line writes when it happened. */
function shortDateTime(instant: string): string {
  return [formatShortDate(instant), formatInstantTime(instant)].filter(Boolean).join(", ");
}
