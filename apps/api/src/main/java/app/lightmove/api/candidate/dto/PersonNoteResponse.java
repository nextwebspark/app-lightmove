package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.UUID;

/** A note on a person, as the drawer lists it. Staff-only: no client seat route returns one. */
public record PersonNoteResponse(
        UUID id,
        /** A {@code PersonNoteKind} wire token. */
        String kind,
        String body,
        /** A {@code NoteFormat} wire token: how {@code body} is to be read. */
        String format,
        boolean pinned,
        /** The position the note was written about, or null for a note about the person. */
        UUID projectId,
        String projectTitle,
        UUID authorUserId,
        String authorName,
        String authorAvatarUrl,
        Instant createdAt,
        Instant editedAt,
        String editedByName,
        /** Whether the caller may revise or remove it: its author, or a workspace admin, while no answer locks it. */
        boolean editable,
        /** When the call, message or meeting happened; for a plain note, when it was written. */
        Instant occurredAt,
        String title,
        /** The calendar meeting a meeting's notes are about. */
        UUID meetingId,
        /** The Notetaker recording they are about, where the calendar no longer holds its meeting. */
        UUID recordingId,
        /** A {@code NoteOutcome} wire token: how the call or message went, or null where nobody said. */
        String outcome,
        /** It proves a consent answer still standing (V280), so it stays as written: drawn with a lock. */
        boolean lockedAsConsentProof,
        /** The answer it proves, a {@code ConsentChoiceStanding} wire token, or null for any other note. */
        String consentProof
) {

    /** The same note, its position no longer named: read by someone not on that position. */
    public PersonNoteResponse withoutPositionTitle() {
        return new PersonNoteResponse(id, kind, body, format, pinned, projectId, null, authorUserId, authorName,
                authorAvatarUrl, createdAt, editedAt, editedByName, editable, occurredAt, title, meetingId, recordingId,
                outcome, lockedAsConsentProof, consentProof);
    }
}
