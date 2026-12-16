package app.lightmove.api.candidate.model;

import java.time.Instant;
import java.time.ZoneOffset;

/**
 * How long each consent standing holds a person before the retention review lists them (#1475, E1, agreed with counsel
 * on 23 Nov 2026). Keep on file runs to its own date and Do not contact has no clock of its own, so neither is here.
 */
public final class ConsentClocks {

    /** Grey: no consent in force, held on legitimate interests, six months after the last activity. */
    public static final int NO_CONSENT_MONTHS = 6;
    /** Orange: asked and not answered, three months from the request, though the request itself lapses at 30 days. */
    public static final int ASKED_MONTHS = 3;
    /** Light green: a consent for a position lasts while it is open and this long after it closes. */
    public static final int AFTER_POSITION_CLOSES_MONTHS = 12;

    private ConsentClocks() {
    }

    /** The day a consent for a position closed at {@code closedAt} ends (E1). */
    public static Instant afterPositionCloses(Instant closedAt) {
        return closedAt.atZone(ZoneOffset.UTC).plusMonths(AFTER_POSITION_CLOSES_MONTHS).toInstant();
    }
}
