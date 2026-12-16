package app.lightmove.api.candidate.model;

import app.lightmove.api.core.email.model.UnsubscribeLink;

/**
 * Where a privacy link's raw token is opened: the person's page, its stop confirmation, and the one-click POST; and where
 * a firm's standard notice is read.
 */
public record PrivacyLinkUrls(String baseUrl) {

    public String pageOf(String token) {
        return baseUrl + "/privacy/" + token;
    }

    public String standardNoticeOf(String key) {
        return baseUrl + "/privacy-notice/" + key;
    }

    public UnsubscribeLink stopOf(String token) {
        return new UnsubscribeLink(pageOf(token) + "?action=opt-out",
                baseUrl + "/api/v1/privacy/links/" + token + "/opt-out");
    }
}
