package app.lightmove.api.retention.model;

import java.time.Instant;

/** Who the never-contacted rule reaches now: added before {@code cutoff}; null months and cutoff while it is off. */
public record NeverContactedDue(Integer months, Instant cutoff, long total) {}
