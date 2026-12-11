package app.lightmove.api.privacynotice.dto;

import java.time.LocalDate;

/**
 * The facts Uncava's standard privacy notice is written from (V285). The text itself is the SPA's, one edition at a
 * time; {@code jurisdiction} and {@code lawfulBasis} are wire tokens, {@code retentionMonths} null for never.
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
        String uncavaNoticeUrl
) implements StandardNoticePageResponse {}
