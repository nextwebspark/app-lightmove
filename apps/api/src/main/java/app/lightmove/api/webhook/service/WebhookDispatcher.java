package app.lightmove.api.webhook.service;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.crypto.model.EncryptionContext;
import app.lightmove.api.core.crypto.service.SecretCipher;
import app.lightmove.api.core.http.model.GuardedFetchFailure;
import app.lightmove.api.core.tenant.EveryWorkspace;
import app.lightmove.api.core.tenant.TenantResolvers;
import app.lightmove.api.webhook.model.WebhookDeliveryRow;
import app.lightmove.api.webhook.model.WebhookEndpoint;
import app.lightmove.api.webhook.repository.WebhookEndpointRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends what is due, a workspace at a time: each row claimed and committed before it is sent, so no transaction is
 * held open across a stranger's server, then its outcome recorded. A failure is retried after 1 minute, 5, 30, 2
 * hours, 6 and 24, then given up; an endpoint failing {@link #DISABLE_AFTER} deliveries in a row is switched off.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookDispatcher {

    public static final String SECRET_PURPOSE = "webhook-signing-secret";
    static final int DISABLE_AFTER = 20;
    static final List<Duration> BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(6), Duration.ofHours(24));
    private static final Duration LEASE = Duration.ofMinutes(5);
    private static final Duration KEPT = Duration.ofDays(30);
    private static final int BATCH = 50;

    private final EveryWorkspace workspaces;
    private final TenantResolvers resolvers;
    private final TransactionTemplate transactions;
    private final WebhookDeliveries deliveries;
    private final WebhookEndpointRepository endpoints;
    private final WebhookTransport transport;
    private final SecretCipher cipher;
    private final AuditService audit;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${lightmove.webhooks.dispatch-delay:PT15S}")
    public void scheduled() {
        dispatchDue(clock.instant());
    }

    @Scheduled(cron = "0 23 * * * *", zone = "UTC")
    public void purge() {
        int purged = deliveries.purgeBefore(clock.instant().minus(KEPT));
        if (purged > 0) {
            log.info("Purged {} webhook deliveries older than 30 days", purged);
        }
    }

    /** One pass over every workspace with a delivery due; answers how many were sent. */
    public int dispatchDue(Instant now) {
        return workspaces.sum(resolvers.workspacesWithWebhookDeliveriesDue(now), workspaceId -> dispatchIn(workspaceId,
                now));
    }

    private int dispatchIn(UUID workspaceId, Instant now) {
        List<WebhookDeliveryRow> claimed = transactions.execute(status -> deliveries.claimDue(workspaceId, now, LEASE,
                BATCH));
        int sent = 0;
        for (WebhookDeliveryRow delivery : claimed == null ? List.<WebhookDeliveryRow>of() : claimed) {
            try {
                sent += send(workspaceId, delivery) ? 1 : 0;
            } catch (RuntimeException failed) {
                log.error("Webhook delivery {} failed to run; it is retried when its claim lapses", delivery.id(),
                        failed);
            }
        }
        return sent;
    }

    private boolean send(UUID workspaceId, WebhookDeliveryRow delivery) {
        Optional<WebhookEndpoint> found = transactions.execute(status ->
                endpoints.findByIdAndWorkspaceId(delivery.endpointId(), workspaceId));
        if (found == null || found.isEmpty() || !found.get().isActive()) {
            transactions.executeWithoutResult(status -> deliveries.gaveUp(delivery.id(), null,
                    "The endpoint is switched off"));
            return false;
        }
        WebhookEndpoint endpoint = found.get();
        String secret = cipher.decrypt(endpoint.getSecretCiphertext(),
                new EncryptionContext(workspaceId, SECRET_PURPOSE));
        byte[] body = delivery.payload().getBytes(StandardCharsets.UTF_8);
        long timestamp = clock.instant().getEpochSecond();
        Map<String, String> headers = Map.of(
                "webhook-id", delivery.eventId().toString(),
                "webhook-timestamp", Long.toString(timestamp),
                "webhook-signature", WebhookSigner.sign(secret, delivery.eventId().toString(), timestamp, body),
                "User-Agent", "Uncava-Webhooks/1");

        Integer statusCode = null;
        String error = null;
        try {
            statusCode = transport.post(URI.create(endpoint.getUrl()), headers, body);
        } catch (GuardedFetchFailure failure) {
            error = failure.kind().name();
        } catch (RuntimeException failure) {
            error = failure.getClass().getSimpleName();
        }
        boolean ok = statusCode != null && statusCode >= 200 && statusCode < 300;
        Integer answered = statusCode;
        String why = ok ? null : error != null ? error : "HTTP " + statusCode;
        Instant at = clock.instant();
        transactions.executeWithoutResult(status -> {
            WebhookEndpoint current = endpoints.findByIdAndWorkspaceId(endpoint.getId(), workspaceId).orElse(null);
            if (ok) {
                deliveries.delivered(delivery.id(), answered, at);
                if (current != null) {
                    current.delivered();
                }
                return;
            }
            if (delivery.attempts() > BACKOFF.size()) {
                deliveries.gaveUp(delivery.id(), answered, why);
            } else {
                deliveries.retryAt(delivery.id(), answered, why, at.plus(BACKOFF.get(delivery.attempts() - 1)));
            }
            if (current != null && current.failed(DISABLE_AFTER)) {
                audit.event(ProjectEventType.WEBHOOK_ENDPOINT_DISABLED).workspace(workspaceId)
                        .detail("endpointId", current.getId().toString())
                        .detail("host", URI.create(current.getUrl()).getHost())
                        .record();
                log.warn("Webhook endpoint {} switched off after {} failed deliveries", current.getId(),
                        DISABLE_AFTER);
            }
        });
        return ok;
    }
}
