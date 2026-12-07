package app.lightmove.api.retention.dto;

import java.time.Instant;

/** How many the never-contacted rule reaches now, added before {@code cutoff}; null months while the rule is off. */
public record NeverContactedDueResponse(Integer months, Instant cutoff, long total) {}
