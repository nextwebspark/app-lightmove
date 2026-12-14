package app.lightmove.api.core.config;

import org.springframework.boot.context.properties.bind.DefaultValue;

/** Whether the people controls of epic #917 are offered; off, their controllers are never made. */
public record DataProtectionSettings(
        @DefaultValue("false") boolean enabled,
        /** Privacy notices one workspace may send in a day (#923): a brake on Uncava's sender, not on the firm. */
        @DefaultValue("500") int privacyNoticesPerDay,
        /**
         * Offers Uncava's standard privacy notice (V285) as every firm's notice until it links its own. Off until counsel
         * signs off its text: on, every firm with a name and privacy contact starts telling people under it.
         */
        @DefaultValue("false") boolean standardNotice) {

    public static final String SWITCH = "lightmove.data-protection.enabled";
    public static final String STANDARD_NOTICE_SWITCH = "lightmove.data-protection.standard-notice";
}
