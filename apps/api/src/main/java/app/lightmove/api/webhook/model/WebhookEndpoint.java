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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** An admin's HTTPS address for webhook events (V260). Its secret is held encrypted, never raw. */
@Entity
@Table(name = "app_lm_webhook_endpoint")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WebhookEndpoint extends BaseEntity {

    public static final String ACTIVE = "ACTIVE";
    public static final String DISABLED = "DISABLED";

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

    public void delivered() {
        this.consecutiveFailures = 0;
    }

    /** Answers whether this failure switched it off. */
    public boolean failed(int disableAfter) {
        consecutiveFailures++;
        if (isActive() && consecutiveFailures >= disableAfter) {
            status = DISABLED;
            return true;
        }
        return false;
    }
}
