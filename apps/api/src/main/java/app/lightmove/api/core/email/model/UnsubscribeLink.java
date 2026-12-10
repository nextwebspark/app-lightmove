package app.lightmove.api.core.email.model;

/**
 * The stop a candidate's email carries (#924): {@code pageUrl}, the footer's "Stop emails from us", opens their page on
 * a confirmation, so a mail scanner opening it stops nothing; {@code oneClickUrl} is the RFC 8058
 * {@code List-Unsubscribe} target a mail app posts to when they press its own Unsubscribe.
 */
public record UnsubscribeLink(String pageUrl, String oneClickUrl) {

    public UnsubscribeLink {
        if (pageUrl == null || oneClickUrl == null) {
            throw new IllegalArgumentException("Both the page and the one-click address are required");
        }
    }
}
