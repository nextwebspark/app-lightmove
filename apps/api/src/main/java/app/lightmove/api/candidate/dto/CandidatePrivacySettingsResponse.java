package app.lightmove.api.candidate.dto;

import java.util.List;

/**
 * Settings → Data & retention → Candidate privacy, and what the drawer needs to offer a notice. {@code
 * defaultLawfulBasis} is a {@code LawfulBasis} wire token and {@code privacyMode} a {@code CandidatePrivacyMode} one;
 * {@code readyForConsent} says consent requests can be sent (#1267). {@code jurisdiction} is a {@code
 * PrivacyJurisdiction} token or null; {@code consentRequired} says it locks consent mode and the Consent basis (#1479),
 * and {@code consentRequiredJurisdictions} names every jurisdiction that would, so the card can lock on a choice.
 * {@code noticeVersion} is the firm's notice version in force (#1474), null before the first is published.
 */
public record CandidatePrivacySettingsResponse(
        String controllerName,
        String privacyContactEmail,
        String noticeUrl,
        String defaultLawfulBasis,
        boolean readyForNotices,
        String privacyMode,
        boolean keepOnFile,
        int keepOnFileMonths,
        boolean shareWithClient,
        boolean marketing,
        int renewalDaysBefore,
        boolean readyForConsent,
        String jurisdiction,
        boolean consentRequired,
        List<String> consentRequiredJurisdictions,
        String noticeVersion
) {}
