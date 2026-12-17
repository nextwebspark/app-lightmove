package app.lightmove.api.webhook.model;

/** A subscription just made, with its signing secret: answered once, in the response that made it. */
public record IssuedWebhookSubscription(WebhookSubscription subscription, String secret) {

    @Override
    public String toString() {
        return "IssuedWebhookSubscription[subscription=" + subscription + ", secret=<redacted>]";
    }
}
