package app.lightmove.api.core.ratelimit.service;

import app.lightmove.api.core.audit.constant.SecurityEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.RateLimitSettings;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.security.service.ClientIpResolver;
import app.lightmove.api.core.security.token.Tokens;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The auth endpoints' rate limits, each checking a per-IP budget (credential stuffing) and a per-email
 * one (a botnet on one account). Not a filter: the email lives in the request body.
 */
@Component
public class RateLimitGuard {

    private final RateLimiter limiter;
    private final AuditService audit;
    private final ClientIpResolver clientIpResolver;
    private final RateLimitSettings config;

    public RateLimitGuard(RateLimiter limiter, AuditService audit, ClientIpResolver clientIpResolver,
                          LightMoveProperties properties) {
        this.limiter = limiter;
        this.audit = audit;
        this.clientIpResolver = clientIpResolver;
        this.config = properties.auth().rateLimit();
    }

    public void checkLogin(String email, HttpServletRequest request) {
        checkRateLimit("login", email, request, config.loginAttemptsPerMinute(), Duration.ofMinutes(1));
    }

    public void checkSignup(String email, HttpServletRequest request) {
        checkRateLimit("signup", email, request, config.signupAttemptsPerHour(), Duration.ofHours(1));
    }

    public void checkVerificationResend(String email, HttpServletRequest request) {
        checkRateLimit("verify-resend", email, request, config.verificationResendsPerHour(), Duration.ofHours(1));
    }

    /** The request only: a budget on redeeming would let an attacker lock a victim out of their own reset. */
    public void checkPasswordResetRequest(String email, HttpServletRequest request) {
        checkRateLimit("password-reset", email, request, config.passwordResetRequestsPerHour(), Duration.ofHours(1));
    }

    public void checkSsoLookup(String email, HttpServletRequest request) {
        checkRateLimit("sso-lookup", email, request, config.ssoLookupsPerMinute(), Duration.ofMinutes(1));
    }

    /**
     * Keyed on the challenge rather than an address: the request carries no email. The lockout counter is the real
     * brake on guessing a code; this spares the database a flood of them.
     */
    public void checkMfaVerify(String challengeToken, HttpServletRequest request) {
        String challengeKey = challengeToken == null ? "" : Tokens.hash(challengeToken);
        checkRateLimit("mfa-verify", challengeKey, request, config.mfaVerifyAttemptsPerMinute(), Duration.ofMinutes(1));
    }

    /** Each change asks for the current password, which does not feed the lockout counter: this is its brake. */
    public void checkMfaChange(String email, HttpServletRequest request) {
        checkRateLimit("mfa-change", email, request, config.mfaChangeAttemptsPerHour(), Duration.ofHours(1));
    }

    /** The brake on guessing a six-digit code from a stolen session; sized as a two-factor change, counted apart. */
    public void checkPlatformStepUp(String email, HttpServletRequest request) {
        checkRateLimit("platform-step-up", email, request, config.mfaChangeAttemptsPerHour(), Duration.ofHours(1));
    }

    /** The only brake on guessing the current password, which deliberately does not feed the lockout counter. */
    public void checkPasswordChange(String email, HttpServletRequest request) {
        checkRateLimit("password-change", email, request, config.passwordChangeAttemptsPerHour(), Duration.ofHours(1));
    }

    /** Blast radius: a stolen access token must not mint long-lived extension refresh tokens repeatedly. */
    public void checkExtensionPairing(String email, HttpServletRequest request) {
        checkRateLimit("extension-pairing", email, request, config.extensionPairingsPerHour(),
                config.extensionPairingsPerHourPerIp(), Duration.ofHours(1));
    }

    public void checkOnboardingCompanySearch(String email, HttpServletRequest request) {
        checkRateLimit("onboarding-company-search", email, request, config.onboardingCompanySearchesPerMinute(),
                Duration.ofMinutes(1));
    }

    public void checkWorkspaceCreation(String email, HttpServletRequest request) {
        checkRateLimit("workspace-creation", email, request, config.workspaceCreationsPerHour(),
                config.workspaceCreationsPerHourPerIp(), Duration.ofHours(1));
    }

    /** The public booking page, keyed on the caller's IP and the link: nobody signs in to open one. */
    public void checkBookingPageOpen(String slug, HttpServletRequest request) {
        checkRateLimit("booking-page-open", slug, request, config.bookingPageOpensPerMinute(), Duration.ofMinutes(1));
    }

    /** Booking through the public page, keyed like opening it: on the caller's IP and the link. */
    public void checkBookingPageBook(String slug, HttpServletRequest request) {
        checkRateLimit("booking-page-book", slug, request, config.bookingPageBookingsPerHour(), Duration.ofHours(1));
    }

    /** A privacy page (#923), keyed on the caller's IP and the link's hash: nobody signs in to open one. */
    public void checkPrivacyPageOpen(String tokenHash, HttpServletRequest request) {
        checkRateLimit("privacy-page-open", tokenHash, request, config.privacyPageOpensPerMinute(),
                Duration.ofMinutes(1));
    }

    /**
     * The firm's standard privacy notice (V285), by address alone: the key is printed in every email the firm sends, so
     * a budget on it would let a handful of addresses hold a firm's notice of record shut for everyone it tells.
     */
    public void checkStandardNoticeOpen(HttpServletRequest request) {
        if (!config.enabled()) {
            return;
        }
        if (limiter.tryAcquire("standard-notice-open:ip:%s".formatted(clientIp(request)),
                config.privacyPageOpensPerMinute(), Duration.ofMinutes(1))) {
            return;
        }
        audit.event(SecurityEventType.RATE_LIMIT_EXCEEDED)
                .failed()
                .from(request)
                .detail("action", "standard-notice-open")
                .detail("exhausted", "ip")
                .record();
        throw ApiException.of(ErrorCode.RATE_LIMITED);
    }

    /** An objection or request from a privacy page, keyed like opening it. */
    public void checkPrivacyPageRequest(String tokenHash, HttpServletRequest request) {
        checkRateLimit("privacy-page-request", tokenHash, request, config.privacyPageRequestsPerHour(),
                Duration.ofHours(1));
    }

    /** Stop emails from an outreach email's link: a mail provider posts for many people from one IP (RFC 8058). */
    public void checkPrivacyOptOut(String tokenHash, HttpServletRequest request) {
        checkRateLimit("privacy-opt-out", tokenHash, request, config.privacyOptOutsPerHour(),
                config.privacyOptOutsPerHourPerIp(), Duration.ofHours(1));
    }

    /** Keyed on the person, as an email keys the others: the request is signed in and carries none. */
    public void checkDeviceTimeZoneReport(UUID userId, HttpServletRequest request) {
        checkRateLimit("device-time-zone", userId.toString(), request, config.deviceTimeZoneReportsPerHour(),
                config.deviceTimeZoneReportsPerHourPerIp(), Duration.ofHours(1));
    }

    public void checkAvatarChange(UUID userId, HttpServletRequest request) {
        checkRateLimit("avatar-change", userId.toString(), request, config.avatarChangesPerHour(),
                config.avatarChangesPerHourPerIp(), Duration.ofHours(1));
    }

    /** A document converted for Download as PDF: LibreOffice runs for each one, so a brake per person and office IP. */
    public void checkDocumentPdfConversion(UUID userId, HttpServletRequest request) {
        checkRateLimit("document-pdf", userId.toString(), request, config.documentPdfConversionsPerHour(),
                config.documentPdfConversionsPerHourPerIp(), Duration.ofHours(1));
    }

    /** A Custom signature's picture: each is decoded and stored, so a brake per person and per office IP. */
    public void checkSignaturePictureUpload(UUID userId, HttpServletRequest request) {
        checkRateLimit("signature-picture-upload", userId.toString(), request, config.signaturePictureUploadsPerHour(),
                config.signaturePictureUploadsPerHourPerIp(), Duration.ofHours(1));
    }

    /** A signature's test email goes to the sender's own mailbox only; this keeps it from counting as a sending loop. */
    public void checkSignatureTestSend(UUID userId, HttpServletRequest request) {
        checkRateLimit("signature-test-send", userId.toString(), request, config.signatureTestSendsPerHour(),
                config.signatureTestSendsPerHourPerIp(), Duration.ofHours(1));
    }

    /**
     * Invitation emails: per address, one from the workspace's budget and one from the recipient's, kept across
     * every workspace. Checked before anything is issued, so a refused batch sends nobody.
     */
    public void checkInvitations(UUID workspaceId, Collection<String> recipients, HttpServletRequest request) {
        if (!config.enabled() || recipients.isEmpty()) {
            return;
        }
        Duration window = Duration.ofHours(1);
        for (String recipient : recipients) {
            if (!limiter.tryAcquire("invite:workspace:%s".formatted(workspaceId),
                    config.invitationsPerHourPerWorkspace(), window)) {
                refuseInvitations(workspaceId, "workspace", request);
            }
            String normalised = recipient.trim().toLowerCase(Locale.ROOT);
            if (!limiter.tryAcquire("invite:recipient:%s".formatted(normalised),
                    config.invitationsPerHourPerRecipient(), window)) {
                refuseInvitations(workspaceId, "recipient", request);
            }
        }
    }

    private void refuseInvitations(UUID workspaceId, String exhausted, HttpServletRequest request) {
        audit.event(SecurityEventType.RATE_LIMIT_EXCEEDED)
                .failed()
                .workspace(workspaceId)
                .from(request)
                .detail("action", "invitation")
                .detail("exhausted", exhausted)
                .record();
        throw ApiException.of(ErrorCode.RATE_LIMITED);
    }

    /** The address alone: the token is what a scan varies, so a budget on it would brake nobody. */
    public void checkAvatarRead(HttpServletRequest request) {
        if (!config.enabled()) {
            return;
        }
        if (limiter.tryAcquire("avatar-read:ip:%s".formatted(clientIp(request)), config.avatarReadsPerMinute(),
                Duration.ofMinutes(1))) {
            return;
        }
        audit.event(SecurityEventType.RATE_LIMIT_EXCEEDED)
                .failed()
                .from(request)
                .detail("action", "avatar-read")
                .detail("exhausted", "ip")
                .record();
        throw ApiException.of(ErrorCode.RATE_LIMITED);
    }

    private void checkRateLimit(String action, String email, HttpServletRequest request, int limit, Duration window) {
        checkRateLimit(action, email, request, limit, limit, window);
    }

    private void checkRateLimit(String action, String email, HttpServletRequest request,
                                int emailLimit, int ipLimit, Duration window) {
        if (!config.enabled()) {
            return;
        }

        String ip = clientIp(request);
        String normalisedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);

        // Both consumed, not short-circuited: an attempt counts against its account even when the IP
        // budget refused it.
        boolean withinIpBudget = limiter.tryAcquire("%s:ip:%s".formatted(action, ip), ipLimit, window);
        boolean withinEmailBudget =
                limiter.tryAcquire("%s:email:%s".formatted(action, normalisedEmail), emailLimit, window);

        if (withinIpBudget && withinEmailBudget) {
            return;
        }

        audit.event(SecurityEventType.RATE_LIMIT_EXCEEDED)
                .failed()
                .from(request)
                .detail("action", action)
                .detail("exhausted", !withinIpBudget ? "ip" : "email")
                .record();

        throw ApiException.of(ErrorCode.RATE_LIMITED);
    }

    /** Never the leftmost {@code X-Forwarded-For}: a caller-supplied value made every request a fresh bucket. */
    private String clientIp(HttpServletRequest request) {
        return clientIpResolver.resolve(request);
    }
}
