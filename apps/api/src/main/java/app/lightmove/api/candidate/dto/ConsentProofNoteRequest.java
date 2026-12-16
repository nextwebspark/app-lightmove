package app.lightmove.api.candidate.dto;

import app.lightmove.api.candidate.model.PersonNote;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * The note proving a recorded answer (V280): {@code kind} a {@code PersonNoteKind} token (call, meeting, email,
 * linkedin, whatsapp or general) that also says how the answer came; {@code occurredAt} when they answered, now if
 * left out.
 */
public record ConsentProofNoteRequest(String kind, @Size(max = PersonNote.MAX_BODY) String body, Instant occurredAt) {

    /** The body is the person's data: a log line says whether there is one, never what it says. */
    @Override
    public String toString() {
        return "ConsentProofNoteRequest[kind=" + kind + ", body=" + (body == null ? "none" : "<redacted>")
                + ", occurredAt=" + occurredAt + "]";
    }
}
