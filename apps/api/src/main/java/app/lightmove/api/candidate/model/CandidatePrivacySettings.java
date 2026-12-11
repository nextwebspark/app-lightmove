package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidatePrivacyMode;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import app.lightmove.api.candidate.constant.StandardNoticeEdition;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

/**
 * The firm as controller of its candidates (#923): who it is, its notice and version (#1474), its jurisdiction (#1479)
 * and whether it tracks consent (V280), the deployment's {@code JurisdictionPolicy} already applied. Its notice is its
 * own link, a published version's, or else Uncava's standard notice written in its name (V285).
 */
public record CandidatePrivacySettings(
        String controllerName,
        String privacyContactEmail,
        /** The firm's own link, or its latest published version's; null while it uses the standard notice. */
        String ownNoticeUrl,
        String standardNoticeUrl,
        LawfulBasis defaultLawfulBasis,
        boolean trackConsent,
        boolean keepOnFile,
        int keepOnFileMonths,
        boolean shareWithClient,
        boolean marketing,
        int renewalDaysBefore,
        PrivacyJurisdiction jurisdiction,
        String publishedNoticeVersion,
        /** When the firm last saved these; null before it has. */
        Instant changedAt
) {

    /** No row yet: nothing set but the standard notice, and the version published before any row, if one was. */
    public static CandidatePrivacySettings notSetUp(String standardNoticeUrl, String publishedNoticeVersion) {
        return new CandidatePrivacySettings(null, null, null, standardNoticeUrl, LawfulBasis.LEGITIMATE_INTEREST, false,
                true, 24, true, false, 30, null, publishedNoticeVersion, null);
    }

    /** The link every notice, footer and page sends people to. */
    public String noticeUrl() {
        return ownNoticeUrl != null ? ownNoticeUrl : standardNoticeUrl;
    }

    public boolean usesStandardNotice() {
        return ownNoticeUrl == null && standardNoticeUrl != null;
    }

    /** The version a telling or an answer records: a published one, or the standard notice's edition. */
    public String noticeVersion() {
        if (publishedNoticeVersion != null) {
            return publishedNoticeVersion;
        }
        return usesStandardNotice() ? StandardNoticeEdition.CURRENT : null;
    }

    /** The mode every gate not yet moved to {@link #trackConsent} reads, kept in step with it. */
    public CandidatePrivacyMode mode() {
        return trackConsent ? CandidatePrivacyMode.CONSENT : CandidatePrivacyMode.NOTICES;
    }

    /** A notice names the firm, says where to write and links a notice; without all three none is sent. */
    public boolean isReadyForNotices() {
        return controllerName != null && privacyContactEmail != null && noticeUrl() != null;
    }

    public boolean isReadyForConsent() {
        return isReadyForNotices() && trackConsent && !offeredPurposes().isEmpty();
    }

    public Set<ConsentPurpose> offeredPurposes() {
        Set<ConsentPurpose> offered = EnumSet.noneOf(ConsentPurpose.class);
        if (keepOnFile) {
            offered.add(ConsentPurpose.KEEP_ON_FILE);
        }
        if (shareWithClient) {
            offered.add(ConsentPurpose.SHARE_WITH_CLIENT);
        }
        if (marketing) {
            offered.add(ConsentPurpose.MARKETING);
        }
        return offered;
    }
}
