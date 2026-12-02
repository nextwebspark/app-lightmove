package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.config.LightMoveProperties;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Which jurisdictions must run in consent mode (#1479, B13), and which may not look up a private email or phone
 * (#1480), read once from the deployment. Whether that is one rule for every UAE workspace or each workspace its own
 * regime is a change to the lists, never to code. An unknown token fails the boot rather than quietly leaving a
 * regulated workspace out.
 */
@Component
public class JurisdictionPolicy {

    private final Set<PrivacyJurisdiction> consentRequired;
    private final List<String> consentRequiredTokens;
    private final Set<PrivacyJurisdiction> contactLookupBlocked;

    public JurisdictionPolicy(LightMoveProperties properties) {
        this.consentRequired = parse(properties.dataProtection().consentModeJurisdictions(),
                "lightmove.data-protection.consent-mode-jurisdictions");
        this.consentRequiredTokens = consentRequired.stream().map(PrivacyJurisdiction::value).toList();
        this.contactLookupBlocked = parse(properties.dataProtection().contactLookupBlockedJurisdictions(),
                "lightmove.data-protection.contact-lookup-blocked-jurisdictions");
    }

    /** The wire tokens of every jurisdiction that requires consent mode, in declaration order. */
    public List<String> consentRequiredTokens() {
        return consentRequiredTokens;
    }

    public boolean requiresConsent(PrivacyJurisdiction jurisdiction) {
        return jurisdiction != null && consentRequired.contains(jurisdiction);
    }

    public boolean blocksContactLookup(PrivacyJurisdiction jurisdiction) {
        return jurisdiction != null && contactLookupBlocked.contains(jurisdiction);
    }

    private static Set<PrivacyJurisdiction> parse(List<String> tokens, String property) {
        Set<PrivacyJurisdiction> parsed = EnumSet.noneOf(PrivacyJurisdiction.class);
        for (String token : tokens == null ? List.<String>of() : tokens) {
            if (token == null || token.isBlank()) {
                continue;
            }
            PrivacyJurisdiction jurisdiction = ApiValueEnum.fromValue(PrivacyJurisdiction.class,
                    token.strip().toLowerCase(Locale.ROOT));
            if (jurisdiction == null) {
                throw new IllegalStateException(property + " names an unknown jurisdiction: " + token);
            }
            parsed.add(jurisdiction);
        }
        return Collections.unmodifiableSet(parsed);
    }
}
