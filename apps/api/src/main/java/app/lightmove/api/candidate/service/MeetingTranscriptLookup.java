package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.TranscriptOnFile;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * The transcripts of the calls a position recorded with a person, answered by {@code notetaker}, which already
 * depends on {@code candidate}, so the dependency stays one-way.
 */
@NamedInterface(name = "api", propagate = false)
public interface MeetingTranscriptLookup {

    /**
     * Newest call first. Only a call whose Meeting note is among {@code liveNoteIds}: a consultant who removed the
     * note took the call out of what the AI reads with it.
     */
    List<TranscriptOnFile> transcriptsOf(UUID workspaceId, UUID projectId, UUID personId,
                                         Collection<UUID> liveNoteIds);

    /** When a transcript of one of the position's calls with the person last arrived or changed; empty with none. */
    Optional<Instant> lastTranscribedAt(UUID workspaceId, UUID projectId, UUID personId);
}
