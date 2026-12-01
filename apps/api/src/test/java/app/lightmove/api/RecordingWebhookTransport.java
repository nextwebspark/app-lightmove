package app.lightmove.api;

import app.lightmove.api.webhook.service.WebhookTransport;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Stands in for every webhook endpoint: records each delivery, and answers what a test tells it to. */
public class RecordingWebhookTransport implements WebhookTransport {

    public record Sent(URI url, Map<String, String> headers, String body) {}

    private final List<Sent> sent = new ArrayList<>();
    private Function<URI, Integer> answer = url -> 200;

    @Override
    public synchronized int post(URI url, Map<String, String> headers, byte[] body) {
        sent.add(new Sent(url, Map.copyOf(headers), new String(body, StandardCharsets.UTF_8)));
        return answer.apply(url);
    }

    public synchronized List<Sent> sentTo(String host) {
        return sent.stream().filter(one -> host.equals(one.url().getHost())).toList();
    }

    public synchronized void answer(Function<URI, Integer> answer) {
        this.answer = answer;
    }

    public synchronized void reset() {
        sent.clear();
        answer = url -> 200;
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        @Primary
        public RecordingWebhookTransport recordingWebhookTransport() {
            return new RecordingWebhookTransport();
        }
    }
}
