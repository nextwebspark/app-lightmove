package app.lightmove.api.webhook.model;

import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * An HTTPS address for webhook events (V260): an admin's, or an API key's own subscription (V290), which hears only
 * what its key may read and goes with it. Its secret is held encrypted, never raw.
 */
// Only changed columns are written: the dispatcher counts failures in SQL, and an admin's edit must not undo a count.
@Entity
@DynamicUpdate
@Table(name = "app_lm_webhook_endpoint")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WebhookEndpoint extends BaseEntity {

    public static final String ACTIVE = "ACTIVE";
    public static final String DISABLED = "DISABLED";
    public static final String ADMIN = "ADMIN";
    public static final String KEY = "KEY";

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "url", nullable = false)
    private String url;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "events", nullable = false)
    private List<String> events;

    @Column(name = "secret_ciphertext", nullable = false)
    private String secretCiphertext;

    @Column(name = "status", nullable = false, length = 16)
    private String status = ACTIVE;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Column(name = "kind", nullable = false, length = 8, updatable = false)
    private String kind = ADMIN;

    @Column(name = "api_key_id", updatable = false)
    private UUID apiKeyId;

    @Column(name = "position_id", updatable = false)
    private UUID positionId;

    public static WebhookEndpoint registered(UUID workspaceId, String url, List<String> events,
                                             String secretCiphertext, UUID createdBy) {
        WebhookEndpoint endpoint = new WebhookEndpoint();
        endpoint.workspaceId = workspaceId;
        endpoint.url = url;
        endpoint.events = List.copyOf(events);
        endpoint.secretCiphertext = secretCiphertext;
        endpoint.createdBy = createdBy;
        return endpoint;
    }

    public static WebhookEndpoint subscribed(UUID workspaceId, UUID apiKeyId, String url, List<String> events,
                                             @Nullable UUID positionId, String secretCiphertext, UUID createdBy) {
        WebhookEndpoint endpoint = registered(workspaceId, url, events, secretCiphertext, createdBy);
        endpoint.kind = KEY;
        endpoint.apiKeyId = apiKeyId;
        endpoint.positionId = positionId;
        return endpoint;
    }

    public boolean isKeySubscription() {
        return KEY.equals(kind);
    }

    public boolean isActive() {
        return ACTIVE.equals(status);
    }

    public boolean hears(String eventType) {
        return events.contains(eventType);
    }

    public void listenTo(List<String> events) {
        this.events = List.copyOf(events);
    }

    public void resecret(String secretCiphertext) {
        this.secretCiphertext = secretCiphertext;
    }

    /** Back on: from the next event, its count of failures started again. */
    public void enable() {
        this.status = ACTIVE;
        this.consecutiveFailures = 0;
    }

    /** Off by an admin's hand: nothing more is sent until it is turned back on. */
    public void disable() {
        this.status = DISABLED;
    }
}
