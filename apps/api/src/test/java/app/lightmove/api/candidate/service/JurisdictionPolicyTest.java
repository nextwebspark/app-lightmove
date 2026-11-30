package app.lightmove.api.candidate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import app.lightmove.api.core.config.DataProtectionSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JurisdictionPolicyTest {

    @Test
    @DisplayName("the deployment's list says which jurisdictions require consent; a blank entry is ignored")
    void readsTheDeploymentsList() {
        JurisdictionPolicy policy = policyOf(List.of("uae", " UAE_DIFC ", ""));

        assertThat(policy.requiresConsent(PrivacyJurisdiction.UAE)).isTrue();
        assertThat(policy.requiresConsent(PrivacyJurisdiction.UAE_DIFC)).isTrue();
        assertThat(policy.requiresConsent(PrivacyJurisdiction.UAE_ADGM)).isFalse();
        assertThat(policy.requiresConsent(PrivacyJurisdiction.EU)).isFalse();
        assertThat(policy.requiresConsent(null)).isFalse();
        assertThat(policy.consentRequiredTokens()).containsExactly("uae", "uae_difc");
    }

    @Test
    @DisplayName("an unknown jurisdiction fails the boot rather than leaving a regulated workspace out")
    void unknownTokenFails() {
        assertThatThrownBy(() -> policyOf(List.of("uae", "dubai"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dubai");
    }

    @Test
    @DisplayName("a firm in the United Arab Emirates starts in the UAE; anywhere else starts unchosen")
    void startingJurisdictionFollowsTheCountry() {
        JurisdictionPolicy policy = policyOf(List.of("uae"));

        assertThat(policy.startingJurisdictionOf("United Arab Emirates")).isEqualTo(PrivacyJurisdiction.UAE);
        assertThat(policy.startingJurisdictionOf(" united arab emirates ")).isEqualTo(PrivacyJurisdiction.UAE);
        assertThat(policy.startingJurisdictionOf("Saudi Arabia")).isNull();
        assertThat(policy.startingJurisdictionOf(null)).isNull();
    }

    private static JurisdictionPolicy policyOf(List<String> tokens) {
        LightMoveProperties properties = mock(LightMoveProperties.class);
        when(properties.dataProtection()).thenReturn(new DataProtectionSettings(true, 500, tokens));
        return new JurisdictionPolicy(properties);
    }
}
