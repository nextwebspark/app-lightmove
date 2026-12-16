package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.NoteOutcome;
import app.lightmove.api.candidate.constant.PersonNoteKind;
import java.time.Instant;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * One of a person's notes as the AI reads it: what kind, when, about which position, what it says and how it went.
 * {@code noteId} only points a draft's source back at the note and is never sent to the model; it is null for an
 * eval case's invented note.
 */
@NamedInterface(name = "api", propagate = false)
public record NoteOnFile(UUID noteId, PersonNoteKind kind, Instant writtenAt, String aboutPosition, String body,
                         NoteOutcome outcome) {}
