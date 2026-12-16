package app.lightmove.api.retention.model;

import java.time.Instant;
import org.springframework.modulith.NamedInterface;

/** The months a firm keeps a record nobody works on (null for never), and when it chose them: null on the default. */
@NamedInterface(name = "api", propagate = false)
public record CandidateRetentionChoice(Integer months, Instant changedAt) {}
