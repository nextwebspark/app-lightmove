package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.List;

/**
 * The public privacy page (#923), read with no session by whoever holds the link. It names the firm and the kinds of
 * data held, never the values, since a link can be forwarded. {@code categories} are wire tokens; {@code source} a
 * {@code CandidateSource} token and {@code lawfulBasis} a {@code LawfulBasis} one. An expired link answers the firm's
 * details alone. {@code purpose} is the link's {@code PrivacyLinkPurpose} token; a consent request lists what it asks
 * in {@code consents}, a manage link the consents in force (#1267). {@code uncavaNoticeUrl} is Uncava's own notice to
 * executives (#1490), null until it is published. A request asked in V280's words names its {@code ConsentAsk} in
 * {@code ask}, the {@code ConsentChoice} tokens it offers in {@code choices}, broadest first, and the one answered on
 * it in {@code choice}, null before an answer. A manage link names the answer in force in {@code choice}, worded as
 * {@code ask}'s, and the answers it may change to in {@code choices}. Any other link answers null and none.
 */
public record PrivacyPageResponse(
        boolean expired,
        String controllerName,
        String privacyContactEmail,
        String noticeUrl,
        String lawfulBasis,
        String source,
        Instant heldSince,
        List<String> categories,
        Instant expiresAt,
        String purpose,
        List<PrivacyPageConsentResponse> consents,
        String uncavaNoticeUrl,
        String ask,
        List<String> choices,
        String choice
) {}
