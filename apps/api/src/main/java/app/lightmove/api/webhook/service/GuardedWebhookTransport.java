package app.lightmove.api.webhook.service;

import app.lightmove.api.core.http.service.GuardedHttpClient;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Every delivery through {@link GuardedHttpClient}: public addresses only, no redirect, ten seconds in all. */
@Component
public class GuardedWebhookTransport implements WebhookTransport {

    private static final int MAX_ANSWER_BYTES = 4 * 1024;

    private final GuardedHttpClient http = GuardedHttpClient.publicOnly("webhook", Duration.ofSeconds(5),
            Duration.ofSeconds(10));

    @Override
    public int post(URI url, Map<String, String> headers, byte[] body) {
        return http.post(url, "application/json", headers, body, MAX_ANSWER_BYTES, response -> response.status());
    }

    @PreDestroy
    void close() throws IOException {
        http.close();
    }
}
