package app.lightmove.api.report.dto;

import java.time.Instant;
import java.util.List;

/**
 * An executive's assessment as the ranking reads it.
 *
 * @param baselineOverall  out of 100 at the brief's weighting, rounded as the drawer's Assessment tab rounds it, with
 *                         no unconfirmed AI draft counted
 * @param retiredCount     scores held against competencies the brief no longer has, never counted
 * @param unconfirmedCount competencies holding an AI draft nobody has confirmed: unscored here (#1469)
 */
public record RankedAssessmentDto(
        String status,
        Instant updatedAt,
        Instant reviewedAt,
        String reviewedByName,
        int baselineOverall,
        int scoredCount,
        int criteriaCount,
        int retiredCount,
        int unconfirmedCount,
        List<RankedScoreDto> scores
) {}
