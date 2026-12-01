package app.lightmove.api.webhook.service;

import java.net.URI;
import java.util.Map;

/** Sends one signed delivery; the seam a test stands in for, since every endpoint is a stranger's HTTPS address. */
public interface WebhookTransport {

    /** The answer's status code, or a {@code GuardedFetchFailure} when there was none. */
    int post(URI url, Map<String, String> headers, byte[] body);
}
