package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStandingTone;
import app.lightmove.api.candidate.constant.ConsentStatus;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where a person stands (#1475) and the day the retention review lists them from: the latest of every clock that holds
 * them. {@code heldWhileOpen} says a consent for a position still open holds them with no date yet; then
 * {@code reviewFrom} is null. The review still lists nobody on a live position, whatever this says.
 */
public record ConsentStanding(ConsentStandingTone tone, Instant reviewFrom, boolean heldWhileOpen) {

    /**
     * @param lastTouch when the person was last touched by anything but a consent line: their last activity, or their
     *                  adding, or the admin's keep
     */
    public static ConsentStanding of(boolean doNotContact, List<PersonConsent> consents, Instant lastTouch,
                                     Instant now) {
        List<Instant> clocks = new ArrayList<>();
        clocks.add(plusMonths(lastTouch, ConsentClocks.NO_CONSENT_MONTHS));
        boolean keepOnFile = false;
        boolean forAPosition = false;
        boolean openPosition = false;
        Instant lastUnansweredAsk = null;
        for (PersonConsent consent : consents) {
            if (consent.isLiveAt(now) && consent.purpose() == ConsentPurpose.KEEP_ON_FILE) {
                keepOnFile = true;
                if (consent.validUntil() != null) {
                    clocks.add(consent.validUntil());
                }
            }
            if (consent.isLiveAt(now) && consent.purpose() == ConsentPurpose.MANDATE) {
                forAPosition = true;
                if (consent.validUntil() == null) {
                    openPosition = true;
                } else {
                    clocks.add(consent.validUntil());
                }
            }
            if (isUnansweredAsk(consent) && (lastUnansweredAsk == null
                    || consent.requestedAt().isAfter(lastUnansweredAsk))) {
                lastUnansweredAsk = consent.requestedAt();
            }
        }
        Instant asked = lastUnansweredAsk == null ? null : plusMonths(lastUnansweredAsk, ConsentClocks.ASKED_MONTHS);
        if (asked != null) {
            clocks.add(asked);
        }
        Instant reviewFrom = openPosition ? null : clocks.stream().max(Comparator.naturalOrder()).orElseThrow();
        return new ConsentStanding(toneOf(doNotContact, keepOnFile, forAPosition, asked, now), reviewFrom,
                openPosition);
    }

    /** The colour alone, which no clock moves: what a list of people draws (#1478). */
    public static ConsentStandingTone toneOf(boolean doNotContact, List<PersonConsent> consents, Instant now) {
        return of(doNotContact, consents, now, now).tone();
    }

    private static ConsentStandingTone toneOf(boolean doNotContact, boolean keepOnFile, boolean forAPosition,
                                              Instant asked, Instant now) {
        return doNotContact ? ConsentStandingTone.DO_NOT_CONTACT
                : keepOnFile ? ConsentStandingTone.KEEP_ON_FILE
                : forAPosition ? ConsentStandingTone.FOR_A_POSITION
                : asked != null && asked.isAfter(now) ? ConsentStandingTone.ASKED
                : ConsentStandingTone.NO_CONSENT;
    }

    /** Asked and never answered since: an open request, or one that lapsed. A no is answered, and holds nobody. */
    private static boolean isUnansweredAsk(PersonConsent consent) {
        return consent.requestedAt() != null
                && (consent.status() == ConsentStatus.REQUESTED || consent.status() == ConsentStatus.EXPIRED)
                && (consent.answeredAt() == null || consent.answeredAt().isBefore(consent.requestedAt()));
    }

    static Instant plusMonths(Instant instant, int months) {
        return instant.atZone(ZoneOffset.UTC).plusMonths(months).toInstant();
    }
}
