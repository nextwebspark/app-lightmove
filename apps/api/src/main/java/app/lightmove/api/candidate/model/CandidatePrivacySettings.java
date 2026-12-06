package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.CandidatePrivacyMode;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import java.util.EnumSet;
import java.util.Set;

/**
 * The firm as controller of its candidates (#923): who it is, its notice and version (#1474), its jurisdiction (#1479)
 * and whether it tracks consent (V280), the deployment's {@code JurisdictionPolicy} already applied.
 */
public record CandidatePrivacySettings(
        String controllerName,
        String privacyContactEmail,
        String noticeUrl,
        LawfulBasis defaultLawfulBasis,
        boolean trackConsent,
        boolean keepOnFile,
        int keepOnFileMonths,
        boolean shareWithClient,
        boolean marketing,
        int renewalDaysBefore,
        PrivacyJurisdiction jurisdiction,
        String noticeVersion
) {

    public static final CandidatePrivacySettings NOT_SET_UP = new CandidatePrivacySettings(null, null, null,
            LawfulBasis.LEGITIMATE_INTEREST, false, true, 24, true, false, 30, null, null);

    public CandidatePrivacySettings withNoticeVersion(String version) {
        return new CandidatePrivacySettings(controllerName, privacyContactEmail, noticeUrl, defaultLawfulBasis,
                trackConsent, keepOnFile, keepOnFileMonths, shareWithClient, marketing, renewalDaysBefore, jurisdiction,
                version);
    }

    /** The mode every gate not yet moved to {@link #trackConsent} reads, kept in step with it. */
    public CandidatePrivacyMode mode() {
        return trackConsent ? CandidatePrivacyMode.CONSENT : CandidatePrivacyMode.NOTICES;
    }

    /** A notice names the firm, says where to write and links its own notice; without all three none is sent. */
    public boolean isReadyForNotices() {
        return controllerName != null && privacyContactEmail != null && noticeUrl != null;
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
