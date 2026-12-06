package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.ConsentAnsweredVia;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStandingTone;
import app.lightmove.api.candidate.constant.ConsentStatus;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** #1475: each consent standing and the clock it sets (E1). */
class ConsentStandingTest {

    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    private static final Instant LAST_TOUCH = Instant.parse("2026-10-01T12:00:00Z");

    @Test
    @DisplayName("no consent is grey, listed six months after the last touch")
    void noConsent() {
        ConsentStanding standing = ConsentStanding.of(false, List.of(), LAST_TOUCH, NOW);

        assertThat(standing.tone()).isEqualTo(ConsentStandingTone.NO_CONSENT);
        assertThat(standing.reviewFrom()).isEqualTo(months(LAST_TOUCH, 6));
        assertThat(standing.heldWhileOpen()).isFalse();
    }

    @Test
    @DisplayName("a consent for an open position is light green and holds them with no date")
    void forAnOpenPosition() {
        ConsentStanding standing = ConsentStanding.of(false,
                List.of(answered(ConsentPurpose.MANDATE, ConsentStatus.GIVEN, null)), LAST_TOUCH, NOW);

        assertThat(standing.tone()).isEqualTo(ConsentStandingTone.FOR_A_POSITION);
        assertThat(standing.heldWhileOpen()).isTrue();
        assertThat(standing.reviewFrom()).isNull();
    }

    @Test
    @DisplayName("a consent for a closed position runs to its date, twelve months after the close")
    void forAClosedPosition() {
        Instant until = Instant.parse("2027-08-01T00:00:00Z");
        ConsentStanding standing = ConsentStanding.of(false,
                List.of(answered(ConsentPurpose.MANDATE, ConsentStatus.GIVEN, until)), LAST_TOUCH, NOW);

        assertThat(standing.tone()).isEqualTo(ConsentStandingTone.FOR_A_POSITION);
        assertThat(standing.reviewFrom()).isEqualTo(until);
    }

    @Test
    @DisplayName("a consent to keep on file is dark green, outranks a position, and the latest clock wins")
    void keepOnFile() {
        Instant keepUntil = Instant.parse("2028-09-18T12:00:00Z");
        ConsentStanding standing = ConsentStanding.of(false, List.of(
                answered(ConsentPurpose.MANDATE, ConsentStatus.GIVEN, Instant.parse("2027-08-01T00:00:00Z")),
                answered(ConsentPurpose.KEEP_ON_FILE, ConsentStatus.GIVEN, keepUntil)), LAST_TOUCH, NOW);

        assertThat(standing.tone()).isEqualTo(ConsentStandingTone.KEEP_ON_FILE);
        assertThat(standing.reviewFrom()).isEqualTo(keepUntil);
    }

    @Test
    @DisplayName("an unanswered ask is orange for three months from the request, even once the request has lapsed")
    void asked() {
        Instant asked = Instant.parse("2026-10-15T09:00:00Z");
        ConsentStanding open = ConsentStanding.of(false, List.of(requested(ConsentStatus.REQUESTED, asked)), LAST_TOUCH,
                NOW);
        ConsentStanding lapsed = ConsentStanding.of(false, List.of(requested(ConsentStatus.EXPIRED, asked)), LAST_TOUCH,
                NOW);

        assertThat(open.tone()).isEqualTo(ConsentStandingTone.ASKED);
        assertThat(lapsed.tone()).isEqualTo(ConsentStandingTone.ASKED);
        assertThat(lapsed.reviewFrom()).isEqualTo(months(LAST_TOUCH, 6));
        ConsentStanding longAgo = ConsentStanding.of(false,
                List.of(requested(ConsentStatus.EXPIRED, Instant.parse("2026-06-01T09:00:00Z"))), LAST_TOUCH, NOW);
        assertThat(longAgo.tone()).isEqualTo(ConsentStandingTone.NO_CONSENT);
    }

    @Test
    @DisplayName("a decline holds nobody: grey again, on the six-month clock")
    void declined() {
        ConsentStanding standing = ConsentStanding.of(false,
                List.of(answered(ConsentPurpose.KEEP_ON_FILE, ConsentStatus.DECLINED, null)), LAST_TOUCH, NOW);

        assertThat(standing.tone()).isEqualTo(ConsentStandingTone.NO_CONSENT);
        assertThat(standing.reviewFrom()).isEqualTo(months(LAST_TOUCH, 6));
    }

    @Test
    @DisplayName("do not contact is red whatever else they gave")
    void doNotContact() {
        ConsentStanding standing = ConsentStanding.of(true, List.of(answered(ConsentPurpose.KEEP_ON_FILE,
                ConsentStatus.GIVEN, Instant.parse("2028-01-01T00:00:00Z"))), LAST_TOUCH, NOW);

        assertThat(standing.tone()).isEqualTo(ConsentStandingTone.DO_NOT_CONTACT);
    }

    private static PersonConsent answered(ConsentPurpose purpose, ConsentStatus status, Instant validUntil) {
        return new PersonConsent(UUID.randomUUID(), UUID.randomUUID(), purpose,
                purpose == ConsentPurpose.MANDATE ? UUID.randomUUID() : null, status, null, null, null, null,
                Instant.parse("2026-09-18T12:00:00Z"), ConsentAnsweredVia.BY_HAND, validUntil, false, null, null, null,
                null, false, null, null, null, null, null, null, null);
    }

    private static PersonConsent requested(ConsentStatus status, Instant requestedAt) {
        return new PersonConsent(UUID.randomUUID(), UUID.randomUUID(), ConsentPurpose.KEEP_ON_FILE, null, status,
                requestedAt, null, null, null, null, null, null, false, null, null, null, null, false, null, null, null,
                null, null, null, null);
    }

    private static Instant months(Instant from, int months) {
        return from.atZone(ZoneOffset.UTC).plusMonths(months).toInstant();
    }
}
