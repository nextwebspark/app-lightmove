package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.ConsentAnsweredVia;
import app.lightmove.api.candidate.constant.ConsentChoiceStanding;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** V280: where a person's answers leave them on one position, and across every position. */
class ConsentChoiceReadingTest {

    private static final Instant NOW = Instant.parse("2027-03-01T12:00:00Z");
    private static final UUID POSITION = UUID.randomUUID();
    private static final UUID ELSEWHERE = UUID.randomUUID();

    @Test
    @DisplayName("an objection is a no on every position, whatever they said yes to before")
    void anObjectionIsANoEverywhere() {
        ConsentChoiceReading reading = ConsentChoiceReading.of(true,
                List.of(answered(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.GIVEN, days(-10), days(700))),
                POSITION, NOW);

        assertThat(reading.standing()).isEqualTo(ConsentChoiceStanding.DECLINED);
        assertThat(reading.answeredAt(days(-1))).as("dated by the objection").isEqualTo(days(-1));
    }

    @Test
    @DisplayName("a yes to every role reads on every position, and ends when keeping them on file does")
    void aYesToEveryRole() {
        Instant until = days(700);
        ConsentChoiceReading reading = ConsentChoiceReading.of(false,
                List.of(answered(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.GIVEN, days(-10), until)),
                POSITION, NOW);

        assertThat(reading.standing()).isEqualTo(ConsentChoiceStanding.ALL_ROLES);
        assertThat(reading.endsAt()).isEqualTo(until);
        assertThat(reading.answeredAt(null)).isEqualTo(days(-10));
    }

    @Test
    @DisplayName("a yes to this role reads on that position alone, and on the person as a whole")
    void aYesToThisRole() {
        List<PersonConsent> held = List.of(answered(ConsentPurpose.MANDATE, POSITION, ConsentStatus.GIVEN, days(-3),
                null));

        assertThat(ConsentChoiceReading.of(false, held, POSITION, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.THIS_ROLE);
        assertThat(ConsentChoiceReading.of(false, held, ELSEWHERE, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.NONE);
        assertThat(ConsentChoiceReading.of(false, held, null, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.THIS_ROLE);
        assertThat(ConsentChoiceReading.positionsForThisRole(held, NOW)).containsExactly(POSITION);
    }

    @Test
    @DisplayName("a no row with no objection behind it is not Declined: a lifted objection leaves no consent")
    void aNoWithoutAnObjectionIsNotDeclined() {
        List<PersonConsent> held = List.of(
                answered(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.DECLINED, days(-2), null),
                answered(ConsentPurpose.MANDATE, POSITION, ConsentStatus.WITHDRAWN, days(-2), null));

        assertThat(ConsentChoiceReading.of(false, held, POSITION, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.NONE);
        assertThat(ConsentChoiceReading.of(false, held, null, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.NONE);
        ConsentChoiceReading objected = ConsentChoiceReading.of(true, held, null, NOW);
        assertThat(objected.standing()).isEqualTo(ConsentChoiceStanding.DECLINED);
        assertThat(objected.answeredAt(days(-1))).as("dated by the no recorded with it").isEqualTo(days(-2));
    }

    @Test
    @DisplayName("a fresh yes after a no stands, and a cleared yes leaves nothing")
    void theLatestAnswerDecides() {
        List<PersonConsent> yesAfterNo = List.of(
                answered(ConsentPurpose.KEEP_ON_FILE, null, ConsentStatus.DECLINED, days(-30), null),
                answered(ConsentPurpose.MANDATE, POSITION, ConsentStatus.GIVEN, days(-1), null));
        List<PersonConsent> cleared = List.of(
                answered(ConsentPurpose.MANDATE, POSITION, ConsentStatus.CLEARED, days(-1), null));

        assertThat(ConsentChoiceReading.of(false, yesAfterNo, POSITION, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.THIS_ROLE);
        assertThat(ConsentChoiceReading.of(false, cleared, POSITION, NOW).standing())
                .isEqualTo(ConsentChoiceStanding.NONE);
    }

    @Test
    @DisplayName("a request still open reads as asked, ending when it lapses")
    void anOpenRequestIsAsked() {
        Instant lapses = days(10);
        ConsentChoiceReading reading = ConsentChoiceReading.of(false, List.of(requested(lapses)), POSITION, NOW);

        assertThat(reading.standing()).isEqualTo(ConsentChoiceStanding.ASKED);
        assertThat(reading.endsAt()).isEqualTo(lapses);
        assertThat(reading.answeredAt(null)).isNull();
    }

    private static PersonConsent answered(ConsentPurpose purpose, UUID projectId, ConsentStatus status,
                                          Instant answeredAt, Instant validUntil) {
        return new PersonConsent(UUID.randomUUID(), UUID.randomUUID(), purpose, projectId, status, null, null, null,
                null, answeredAt, ConsentAnsweredVia.BY_HAND, validUntil, false, null, null, null, null, false, null,
                null, null, null, null, null, null);
    }

    private static PersonConsent requested(Instant expiresAt) {
        return new PersonConsent(UUID.randomUUID(), UUID.randomUUID(), ConsentPurpose.KEEP_ON_FILE, null,
                ConsentStatus.REQUESTED, days(-4), null, null, expiresAt, null, null, null, false, null, null, null,
                null, false, null, null, null, null, null, null, null);
    }

    private static Instant days(long offset) {
        return NOW.plusSeconds(offset * 86_400);
    }
}
