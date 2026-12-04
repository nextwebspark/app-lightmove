package app.lightmove.api.core.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** A draft expiry of zero would expire every draft in review at the next pass, retention switched on or not. */
class RetentionSettingsTest {

    @Test
    void refusesAConfidentialReportDraftExpiryThatIsNotPositive() {
        assertThatThrownBy(() -> withDraftsExpiringAfter(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confidential-report-drafts-after");
        assertThatThrownBy(() -> withDraftsExpiringAfter(Duration.ofDays(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static RetentionSettings withDraftsExpiringAfter(Duration after) {
        return new RetentionSettings("PT1H", Duration.ofDays(30), Duration.ofDays(30), Duration.ofDays(1),
                Duration.ofDays(1), Duration.ofDays(90), Duration.ofDays(90), Duration.ofDays(90), Duration.ofDays(180),
                Duration.ofDays(400), 24, Duration.ofDays(30), "PT15M", Duration.ofDays(7), Duration.ofHours(2), 6, 500,
                "0 40 2 * * *", after);
    }
}
