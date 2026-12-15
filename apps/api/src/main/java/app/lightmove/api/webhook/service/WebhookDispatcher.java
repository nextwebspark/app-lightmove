package app.lightmove.api.webhook.service;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.crypto.model.EncryptionContext;
import app.lightmove.api.core.crypto.service.SecretCipher;
import app.lightmove.api.core.http.model.GuardedFetchFailure;
import app.lightmove.api.core.security.apikey.ApiKeyRepository;
import app.lightmove.api.core.security.apikey.ApiKeyStatus;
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
    private static final int BATCH = 20;
    /** Longer than a whole batch can take to send (BATCH × the transport's 10 s deadline), so a claim never lapses mid-batch. */
    public static final Duration LEASE = Duration.ofMinutes(10);
    private static final int GONE = 410;
    private static final Duration KEPT = Duration.ofDays(30);

    private final EveryWorkspace workspaces;
    private final TenantResolvers resolvers;
    private final TransactionTemplate transactions;
    private final WebhookDeliveries deliveries;
    private final IntegrationEvents events;
    private final WebhookEndpointRepository endpoints;
    private final ApiKeyRepository apiKeys;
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
        int purgedEvents = events.purgeBefore(clock.instant().minus(KEPT));
        if (purgedEvents > 0) {
            log.info("Purged {} integration events older than 30 days", purgedEvents);
        }
        int lapsed = deliveries.purgeLapsedSubscriptions(clock.instant());
        if (lapsed > 0) {
            log.info("Removed {} webhook subscriptions whose API key is revoked or expired", lapsed);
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
            transactions.executeWithoutResult(status -> deliveries.gaveUp(delivery, null,
                    "The endpoint is switched off"));
            return false;
        }
        WebhookEndpoint endpoint = found.get();
        // Checked again at the send: a delivery queued before its key was revoked must not leave after it.
        if (endpoint.isKeySubscription() && !Boolean.TRUE.equals(transactions.execute(status ->
                apiKeys.findById(endpoint.getApiKeyId())
                        .map(key -> key.statusAt(clock.instant()) == ApiKeyStatus.ACTIVE).orElse(false)))) {
            transactions.executeWithoutResult(status -> deliveries.gaveUp(delivery, null,
                    "The subscription's API key is revoked or expired"));
            return false;
        }
        Integer statusCode = null;
        String error = null;
        try {
            // Inside the try: a secret that no longer decrypts is a failed attempt, counted toward switching the
            // endpoint off, never a row left SENDING to be claimed again for ever.
            String secret = cipher.decrypt(endpoint.getSecretCiphertext(),
                    new EncryptionContext(workspaceId, SECRET_PURPOSE));
            byte[] body = delivery.payload().getBytes(StandardCharsets.UTF_8);
            long timestamp = clock.instant().getEpochSecond();
            Map<String, String> headers = Map.of(
                    "webhook-id", delivery.eventId().toString(),
                    "webhook-timestamp", Long.toString(timestamp),
                    "webhook-signature", WebhookSigner.sign(secret, delivery.eventId().toString(), timestamp, body),
                    "User-Agent", "Uncava-Webhooks/1");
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
            if (endpoint.isKeySubscription() && answered != null && answered == GONE) {
                unsubscribeGone(workspaceId, endpoint);
                return;
            }
            if (ok) {
                if (deliveries.delivered(delivery, answered, at)) {
                    deliveries.endpointDelivered(endpoint.getId());
                }
                return;
            }
            boolean recorded = delivery.attempts() > BACKOFF.size()
                    ? deliveries.gaveUp(delivery, answered, why)
                    : deliveries.retryAt(delivery, answered, why, at.plus(BACKOFF.get(delivery.attempts() - 1)));
            if (recorded && deliveries.endpointFailed(endpoint.getId(), DISABLE_AFTER)) {
                audit.event(ProjectEventType.WEBHOOK_ENDPOINT_DISABLED).workspace(workspaceId)
                        .detail("endpointId", endpoint.getId().toString())
                        .detail("host", URI.create(endpoint.getUrl()).getHost())
                        .record();
                log.warn("Webhook endpoint {} switched off after {} failed deliveries", endpoint.getId(),
                        DISABLE_AFTER);
            }
        });
        return ok;
    }

    /** A target answering 410 Gone has removed the workflow behind it: its subscription goes, deliveries and all. */
    private void unsubscribeGone(UUID workspaceId, WebhookEndpoint subscription) {
        endpoints.findById(subscription.getId()).ifPresent(endpoints::delete);
        audit.event(ProjectEventType.WEBHOOK_ENDPOINT_DELETED).workspace(workspaceId)
                .detail("endpointId", subscription.getId().toString())
                .detail("host", URI.create(subscription.getUrl()).getHost())
                .detail("keyId", subscription.getApiKeyId().toString())
                .reason("GONE")
                .record();
    }
}
