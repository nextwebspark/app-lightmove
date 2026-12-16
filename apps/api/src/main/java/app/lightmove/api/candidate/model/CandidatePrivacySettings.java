package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidatePrivacyMode;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.constant.StandardNoticeEdition;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.modulith.NamedInterface;

/**
 * The firm as controller of its candidates (#923): who it is, its notice and version (#1474), and whether it tracks
 * consent (V280). Its notice is its own link, or else Uncava's standard notice written in its name (V285).
 */
@NamedInterface(name = "api", propagate = false)
public record CandidatePrivacySettings(
        String controllerName,
        String privacyContactEmail,
        /** The firm's own link; null while it uses the standard notice. */
        String ownNoticeUrl,
        String standardNoticeUrl,
        LawfulBasis defaultLawfulBasis,
        boolean trackConsent,
        boolean keepOnFile,
        int keepOnFileMonths,
        boolean shareWithClient,
        boolean marketing,
        int renewalDaysBefore,
        /** The version recorded for the firm's own link (V286), null under the standard notice. */
        String publishedNoticeVersion,
        /** When the firm last saved these; null before it has. */
        Instant changedAt
) {

    /** No row yet: nothing set but the standard notice. */
    public static CandidatePrivacySettings notSetUp(String standardNoticeUrl) {
        return new CandidatePrivacySettings(null, null, null, standardNoticeUrl, LawfulBasis.LEGITIMATE_INTEREST, false,
                true, 24, true, false, 30, null, null);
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
