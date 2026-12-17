package app.lightmove.api.webhook.repository;

import app.lightmove.api.webhook.model.WebhookEndpoint;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint, UUID> {

    List<WebhookEndpoint> findByWorkspaceIdOrderByCreatedAtAsc(UUID workspaceId);

    Optional<WebhookEndpoint> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    List<WebhookEndpoint> findByWorkspaceIdAndKindOrderByCreatedAtAsc(UUID workspaceId, String kind);

    Optional<WebhookEndpoint> findByIdAndWorkspaceIdAndKind(UUID id, UUID workspaceId, String kind);

    long countByWorkspaceIdAndKind(UUID workspaceId, String kind);

    List<WebhookEndpoint> findByApiKeyIdOrderByCreatedAtAsc(UUID apiKeyId);

    Optional<WebhookEndpoint> findByIdAndApiKeyId(UUID id, UUID apiKeyId);

    long countByApiKeyId(UUID apiKeyId);
}
