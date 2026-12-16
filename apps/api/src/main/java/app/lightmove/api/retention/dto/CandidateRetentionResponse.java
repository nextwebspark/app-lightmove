package app.lightmove.api.retention.dto;

import java.util.List;

/** Settings → Data & retention's period: the workspace's, or the deployment's where it has not chosen. */
public record CandidateRetentionResponse(
        /** Months a candidate nobody works with is kept before they are due; null is never. */
        Integer months,
        /** False while the workspace keeps the deployment's default. */
        boolean chosen,
        /** The deployment's default, null for never. */
        Integer defaultMonths,
        List<Integer> options,
        /** Months after which the never-contacted are due under #1490's rule; null while that rule is off. */
        Integer neverContactedMonths,
        /** Whether the daily pass erases them without anyone pressing Delete: the admin's choice, off by default. */
        boolean neverContactedAutoErase,
        /** In consent mode each consent standing keeps its own clock and {@code months} stops applying (#1475). */
        boolean consentClocks
) {}
