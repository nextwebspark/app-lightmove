package app.lightmove.api.core.config;

import org.springframework.boot.context.properties.bind.DefaultValue;

/** Per-IP budgets for the abuse-prone auth endpoints — {@code lightmove.auth.rate-limit.*}. */
public record RateLimitSettings(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("10") int loginAttemptsPerMinute,
        @DefaultValue("5") int signupAttemptsPerHour,
        @DefaultValue("3") int verificationResendsPerHour,
        @DefaultValue("3") int passwordResetRequestsPerHour,
        @DefaultValue("10") int passwordChangeAttemptsPerHour,

        @DefaultValue("10") int ssoLookupsPerMinute,

        /** Codes after a correct password; the lockout counter is the real brake, this spares the database. */
        @DefaultValue("10") int mfaVerifyAttemptsPerMinute,

        /** Turning two-factor on or off, and new recovery codes: each asks for the current password. */
        @DefaultValue("10") int mfaChangeAttemptsPerHour,

        /** Pairing the extension: rare and deliberate per account, but a whole firm shares one office IP. */
        @DefaultValue("5") int extensionPairingsPerHour,
        @DefaultValue("60") int extensionPairingsPerHourPerIp,

        /**
         * Signup's company typeahead: an unindexable scan of the universe that needs only a verified
         * session, not a workspace. Debounced keystrokes fit well inside it.
         */
        @DefaultValue("60") int onboardingCompanySearchesPerMinute,

        /** Founding a workspace: a handful per account, but a whole firm signs up from one office IP. */
        @DefaultValue("5") int workspaceCreationsPerHour,
        @DefaultValue("60") int workspaceCreationsPerHourPerIp,

        /** Opening a booking link: public and read-only, so generous; a brake on enumerating slugs. */
        @DefaultValue("30") int bookingPageOpensPerMinute,

        /** Booking through a link: each one is an invite on a consultant's calendar, so a tight brake. */
        @DefaultValue("5") int bookingPageBookingsPerHour,

        /** A profile photo upload or removal: a few per person, but a whole firm sets theirs from one office IP. */
        @DefaultValue("20") int avatarChangesPerHour,
        @DefaultValue("300") int avatarChangesPerHourPerIp,

        /** A Custom signature's pictures: a few logos each, but a whole firm builds theirs from one office IP. */
        @DefaultValue("60") int signaturePictureUploadsPerHour,
        @DefaultValue("600") int signaturePictureUploadsPerHourPerIp,

        /** A signature's test email, sent to the sender's own mailbox. */
        @DefaultValue("20") int signatureTestSendsPerHour,
        @DefaultValue("300") int signatureTestSendsPerHourPerIp,

        /**
         * Invitation emails, counted per address sent to: a firm onboarding its team fits inside the workspace's
         * budget, and the recipient's, kept across every workspace, stops trial workspaces flooding one inbox.
         */
        @DefaultValue("100") int invitationsPerHourPerWorkspace,
        @DefaultValue("5") int invitationsPerHourPerRecipient,

        /**
         * Opening a stored profile photo: public, and a roster draws dozens at once from one office IP. Each answer is
         * cached for a year, so a browser asks once per picture; this is a brake on scanning tokens, nothing more.
         */
        @DefaultValue("1200") int avatarReadsPerMinute,

        /** A browser reporting its zone: a few an hour per person, a whole firm from one office IP. */
        @DefaultValue("30") int deviceTimeZoneReportsPerHour,
        @DefaultValue("600") int deviceTimeZoneReportsPerHourPerIp,

        /** Opening a privacy page from a notice (#923): public and read-only; a brake on scanning tokens. */
        @DefaultValue("30") int privacyPageOpensPerMinute,

        /** An objection or a request from a privacy page: each one tells the firm's admins, so a tight brake. */
        @DefaultValue("10") int privacyPageRequestsPerHour,

        /**
         * An outreach email's stop link, per link and per IP. A mail app's one-click Unsubscribe is posted from
         * the provider's own servers, so one IP speaks for many people and its budget is wide.
         */
        @DefaultValue("10") int privacyOptOutsPerHour,
        @DefaultValue("1000") int privacyOptOutsPerHourPerIp,

        /** Download as PDF: each one runs LibreOffice on the converter, and a whole firm downloads from one office IP. */
        @DefaultValue("60") int documentPdfConversionsPerHour,
        @DefaultValue("600") int documentPdfConversionsPerHourPerIp
) {}
