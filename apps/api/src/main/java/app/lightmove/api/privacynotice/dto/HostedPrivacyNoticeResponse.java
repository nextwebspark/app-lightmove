package app.lightmove.api.privacynotice.dto;

import java.time.LocalDate;

/**
 * The facts Uncava's standard privacy notice is written from (V285). The text itself is the SPA's, one edition at a
 * time; {@code jurisdiction} and {@code lawfulBasis} are wire tokens, {@code retentionMonths} null for never. A firm
 * that now links its own notice answers its name and {@code replacedBy}, nothing else.
 */
public record HostedPrivacyNoticeResponse(
        String firmName,
        String privacyContactEmail,
        boolean agency,
        String jurisdiction,
        String lawfulBasis,
        boolean trackConsent,
        boolean keepOnFile,
        int keepOnFileMonths,
        boolean shareWithClient,
        boolean marketing,
        Integer retentionMonths,
        String edition,
        LocalDate updatedOn,
        String uncavaNoticeUrl,
        String replacedBy
) {

    public static HostedPrivacyNoticeResponse replacedBy(String firmName, String ownNoticeUrl, String uncavaNoticeUrl) {
        return new HostedPrivacyNoticeResponse(firmName, null, false, null, null, false, false, 0, false, false, null,
                null, null, uncavaNoticeUrl, ownNoticeUrl);
    }
}
