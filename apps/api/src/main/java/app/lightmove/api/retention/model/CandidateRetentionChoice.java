package app.lightmove.api.retention.model;

import java.time.Instant;

/** The months a firm keeps a record nobody works on (null for never), and when it chose them: null on the default. */
public record CandidateRetentionChoice(Integer months, Instant changedAt) {}
