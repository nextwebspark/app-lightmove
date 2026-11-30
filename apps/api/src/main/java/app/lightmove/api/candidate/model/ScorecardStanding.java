package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ScorecardStatus;
import java.time.Instant;

/**
 * One assessed executive of a position as the Ranking chapter reads them: who they are, and their assessment tallied
 * against the brief as it stands — the drawer's numbers, less any AI draft nobody has confirmed.
 *
 * @param unconfirmedCount current competencies holding an AI draft nobody has confirmed, tallied as unscored
 */
public record ScorecardStanding(
        RankedPerson person,
        ScorecardStatus status,
        Instant updatedAt,
        Instant reviewedAt,
        String reviewedByName,
        ScorecardTally tally,
        int unconfirmedCount
) {}
