package app.lightmove.api.candidate.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/**
 * One recorded call with a person as the AI reads it: its title, when it started, and every line said.
 * {@code meetingId} is null for a call recorded from a link nobody booked in the app.
 */
@NamedInterface(name = "api", propagate = false)
public record TranscriptOnFile(UUID meetingId, String title, Instant startsAt, List<SpokenLine> lines) {}
