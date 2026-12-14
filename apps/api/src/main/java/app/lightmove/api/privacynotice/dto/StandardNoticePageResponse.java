package app.lightmove.api.privacynotice.dto;

/** What a firm's standard notice link opens (V285): the notice itself, or where the firm's own notice now is. */
public sealed interface StandardNoticePageResponse permits HostedPrivacyNoticeResponse, MovedPrivacyNoticeResponse {}
