package app.lightmove.api.privacynotice.dto;

/** A firm that now links its own notice: an old email's footer still lands somewhere true, and holds no other fact. */
public record MovedPrivacyNoticeResponse(String firmName, String replacedBy, String uncavaNoticeUrl)
        implements StandardNoticePageResponse {}
