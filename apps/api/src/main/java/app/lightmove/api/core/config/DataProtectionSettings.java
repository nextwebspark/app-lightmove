package app.lightmove.api.core.config;

import java.util.List;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Whether the people controls of epic #917 are offered; off, their controllers are never made. */
public record DataProtectionSettings(
        @DefaultValue("false") boolean enabled,
        /** Privacy notices one workspace may send in a day (#923): a brake on Uncava's sender, not on the firm. */
        @DefaultValue("500") int privacyNoticesPerDay,
        /**
         * The jurisdiction tokens (#1479, {@code PrivacyJurisdiction}) whose workspaces must run in consent mode. B13
         * puts the UAE's three here until counsel answers; a deployment changes the list, never the code.
         */
        @DefaultValue({"uae", "uae_difc", "uae_adgm"}) List<String> consentModeJurisdictions,
        /**
         * The jurisdiction tokens whose workspaces may not look up a private email or phone (#1480, B13/B17): none by
         * default since 2026-12-07; a deployment names any it holds off. Enforced whether or not the people controls are
         * on.
         */
        List<String> contactLookupBlockedJurisdictions,
        /**
         * Offers Uncava's standard privacy notice (V285) as every firm's notice until it links its own. Off until counsel
         * signs off its text: on, every firm with a name and privacy contact starts telling people under it.
         */
        @DefaultValue("false") boolean standardNotice) {

    public static final String SWITCH = "lightmove.data-protection.enabled";
    public static final String STANDARD_NOTICE_SWITCH = "lightmove.data-protection.standard-notice";
}
