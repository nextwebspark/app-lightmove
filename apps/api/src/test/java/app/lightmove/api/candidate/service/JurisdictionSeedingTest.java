package app.lightmove.api.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JurisdictionSeedingTest {

    @Test
    @DisplayName("a firm in the United Arab Emirates starts in the UAE, whatever the case; anywhere else starts unchosen")
    void startingJurisdictionFollowsTheCountry() {
        assertThat(JurisdictionSeeding.startingJurisdictionOf("United Arab Emirates")).isEqualTo(PrivacyJurisdiction.UAE);
        assertThat(JurisdictionSeeding.startingJurisdictionOf(" united arab EMIRATES ")).isEqualTo(PrivacyJurisdiction.UAE);
        assertThat(JurisdictionSeeding.startingJurisdictionOf("Saudi Arabia")).isNull();
        assertThat(JurisdictionSeeding.startingJurisdictionOf(null)).isNull();
    }
}
