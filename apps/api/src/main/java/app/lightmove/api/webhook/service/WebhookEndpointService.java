package app.lightmove.api.webhook.service;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.crypto.model.EncryptionContext;
import app.lightmove.api.core.crypto.service.SecretCipher;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.webhook.constant.WebhookEventType;
import app.lightmove.api.webhook.dto.UpdateWebhookEndpointRequest;
import app.lightmove.api.webhook.dto.WebhookDeliveryResponse;
import app.lightmove.api.webhook.dto.WebhookEndpointRequest;
import app.lightmove.api.webhook.dto.WebhookEndpointResponse;
import app.lightmove.api.webhook.dto.WebhookSecretResponse;
import app.lightmove.api.webhook.model.WebhookDeliveryRow;
import app.lightmove.api.webhook.model.WebhookEndpoint;
import app.lightmove.api.webhook.repository.WebhookEndpointRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settings → Webhooks: an admin's endpoints, their secrets and their delivery logs. Never reached through a key or an
 * AI app, and never a key's own subscriptions, which are {@link WebhookSubscriptionService}'s. An address is checked for shape
 * here and for where it resolves on every send, since a name can be pointed somewhere else after it was saved.
 */
@Service
@RequiredArgsConstructor
public class WebhookEndpointService {

    static final int MAX_ENDPOINTS = 10;
    private static final int LOG_ROWS = 50;
    private static final Duration LOG_KEPT = Duration.ofDays(30);

    private final WebhookEndpointRepository endpoints;
    private final WebhookDeliveries deliveries;
    private final WebhookEventRecorder recorder;
    private final SecretCipher cipher;
    private final UserRepository users;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<WebhookEndpointResponse> list(UUID workspaceId) {
        return endpoints.findByWorkspaceIdAndKindOrderByCreatedAtAsc(workspaceId, WebhookEndpoint.ADMIN).stream()
                .map(this::toDto).toList();
    }

    @Transactional
    public WebhookSecretResponse create(UUID userId, UUID workspaceId, WebhookEndpointRequest request,
                                        HttpServletRequest httpRequest) {
        URI url = requireHttps(request.url());
        List<String> events = requireEvents(request.events());
        if (endpoints.countByWorkspaceIdAndKind(workspaceId, WebhookEndpoint.ADMIN) >= MAX_ENDPOINTS) {
            throw ApiException.of(ErrorCode.WEBHOOK_ENDPOINT_LIMIT_REACHED);
        }
        String secret = WebhookSigner.newSecret();
        WebhookEndpoint endpoint = endpoints.save(WebhookEndpoint.registered(workspaceId, url.toString(), events,
                encrypt(workspaceId, secret), userId));
        record(ProjectEventType.WEBHOOK_ENDPOINT_CREATED, userId, endpoint, httpRequest);
        return new WebhookSecretResponse(toDto(endpoint), secret);
    }

    @Transactional
    public WebhookEndpointResponse update(UUID userId, UUID workspaceId, UUID endpointId,
                                          UpdateWebhookEndpointRequest request, HttpServletRequest httpRequest) {
        WebhookEndpoint endpoint = require(workspaceId, endpointId);
        if (request.events() != null) {
            endpoint.listenTo(requireEvents(request.events()));
        }
        if (Boolean.TRUE.equals(request.enabled())) {
            endpoint.enable();
        } else if (Boolean.FALSE.equals(request.enabled())) {
            endpoint.disable();
        }
        record(ProjectEventType.WEBHOOK_ENDPOINT_UPDATED, userId, endpoint, httpRequest);
        return toDto(endpoint);
    }

    @Transactional
    public void delete(UUID userId, UUID workspaceId, UUID endpointId, HttpServletRequest httpRequest) {
        WebhookEndpoint endpoint = require(workspaceId, endpointId);
        record(ProjectEventType.WEBHOOK_ENDPOINT_DELETED, userId, endpoint, httpRequest);
        endpoints.delete(endpoint);
    }

    @Transactional
    public WebhookSecretResponse rotateSecret(UUID userId, UUID workspaceId, UUID endpointId,
                                              HttpServletRequest httpRequest) {
        WebhookEndpoint endpoint = require(workspaceId, endpointId);
        String secret = WebhookSigner.newSecret();
        endpoint.resecret(encrypt(workspaceId, secret));
        record(ProjectEventType.WEBHOOK_SECRET_ROTATED, userId, endpoint, httpRequest);
        return new WebhookSecretResponse(toDto(endpoint), secret);
    }

    @Transactional
    public void sendTest(UUID userId, UUID workspaceId, UUID endpointId) {
        recorder.test(require(workspaceId, endpointId), userId);
    }

    @Transactional(readOnly = true)
    public List<WebhookDeliveryResponse> deliveries(UUID workspaceId, UUID endpointId) {
        WebhookEndpoint endpoint = require(workspaceId, endpointId);
        return deliveries.recentOf(endpoint.getId(), clock.instant().minus(LOG_KEPT), LOG_ROWS).stream()
                .map(WebhookDeliveryResponse::of).toList();
    }

    @Transactional
    public void redeliver(UUID workspaceId, UUID endpointId, UUID deliveryId) {
        WebhookEndpoint endpoint = require(workspaceId, endpointId);
        if (!deliveries.redeliver(endpoint.getId(), deliveryId, clock.instant())) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
    }

    private WebhookEndpoint require(UUID workspaceId, UUID endpointId) {
        return endpoints.findByIdAndWorkspaceIdAndKind(endpointId, workspaceId, WebhookEndpoint.ADMIN)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    String encrypt(UUID workspaceId, String secret) {
        if (!cipher.isAvailable()) {
            throw ApiException.of(ErrorCode.WEBHOOK_SIGNING_UNAVAILABLE);
        }
        return cipher.encrypt(secret, new EncryptionContext(workspaceId, WebhookDispatcher.SECRET_PURPOSE));
    }

    /** An absolute https address with a host, no credentials in it and no fragment. */
    static URI requireHttps(String raw) {
        URI url;
        try {
            url = new URI(raw.strip());
        } catch (URISyntaxException notAUrl) {
            throw invalidUrl();
        }
        if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null || url.getHost().isBlank()
                || url.getRawUserInfo() != null || url.getRawFragment() != null) {
            throw invalidUrl();
        }
        // Stored as https:// in lower case: V260's CHECK reads the scheme case-sensitively.
        return URI.create("https" + url.toString().substring(url.getScheme().length()));
    }

    private static ApiException invalidUrl() {
        return ApiException.withField(ErrorCode.VALIDATION_FAILED, "url",
                "Enter an https:// address on the public internet");
    }

    static List<String> requireEvents(List<String> requested) {
        LinkedHashSet<String> events = new LinkedHashSet<>();
        for (String token : requested) {
            WebhookEventType type = token == null ? null : ApiValueEnum.fromValue(WebhookEventType.class, token);
            if (type == null) {
                throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "events", "Not an event Uncava sends");
            }
            events.add(type.value());
        }
        return List.copyOf(events);
    }

    private void record(ProjectEventType type, UUID userId, WebhookEndpoint endpoint,
                        HttpServletRequest httpRequest) {
        // The host alone: a webhook's path often carries the receiver's own token.
        audit.event(type).actor(userId).workspace(endpoint.getWorkspaceId()).from(httpRequest)
                .detail("endpointId", endpoint.getId() == null ? "" : endpoint.getId().toString())
                .detail("host", URI.create(endpoint.getUrl()).getHost())
                .record();
    }

    private WebhookEndpointResponse toDto(WebhookEndpoint endpoint) {
        Optional<WebhookDeliveryRow> last = endpoint.getId() == null ? Optional.empty()
                : deliveries.latestOf(endpoint.getId());
        return new WebhookEndpointResponse(endpoint.getId(), endpoint.getUrl(), endpoint.getEvents(),
                endpoint.getStatus(), endpoint.getConsecutiveFailures(), endpoint.getCreatedBy(),
                endpoint.getCreatedBy() == null ? null
                        : users.findById(endpoint.getCreatedBy()).map(User::getFullName).orElse(null),
                endpoint.getCreatedAt(), last.map(WebhookDeliveryRow::status).orElse(null),
                last.map(WebhookDeliveryRow::lastStatusCode).orElse(null),
                last.map(WebhookDeliveryRow::lastError).orElse(null),
                last.map(row -> row.deliveredAt() != null ? row.deliveredAt() : row.createdAt()).orElse(null));
    }
}
