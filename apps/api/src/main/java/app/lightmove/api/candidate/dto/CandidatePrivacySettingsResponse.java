package app.lightmove.api.candidate.dto;

/**
 * Settings → Data & retention → Candidate privacy, and what the drawer needs to offer a notice. {@code
 * defaultLawfulBasis} is a {@code LawfulBasis} wire token, legitimate interests since V286, and {@code privacyMode} a
 * {@code CandidatePrivacyMode} one; {@code readyForConsent} says consent requests can be sent (#1267).
 * {@code noticeVersion} is the version recorded for the firm's own link (#1474), null under the standard notice.
 * {@code noticeUrl} is the firm's own link, null while it uses Uncava's standard notice ({@code usesStandardNotice}),
 * which is always at {@code standardNoticeUrl}.
 * {@code trackConsent} (V280) is whether the firm tracks consent; {@code privacyMode} follows it until the older screens
 * are gone.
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
        String noticeVersion,
        boolean trackConsent,
        boolean usesStandardNotice,
        String standardNoticeUrl
) {}
