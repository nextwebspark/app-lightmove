package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.NoteOutcome;
import app.lightmove.api.candidate.constant.PersonNoteKind;
import java.time.Instant;
import java.util.UUID;

/**
 * One of a person's notes as the AI reads it: what kind, when, about which position, what it says and how it went.
 * {@code noteId} and {@code authorName} only name the note to the consultant reading a draft's sources; neither is
 * sent to the model.
 */
public record NoteOnFile(UUID noteId, PersonNoteKind kind, Instant writtenAt, String aboutPosition, String body,
                         NoteOutcome outcome, String authorName) {}
