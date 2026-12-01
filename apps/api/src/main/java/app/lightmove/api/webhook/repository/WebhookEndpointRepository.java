package app.lightmove.api.webhook.repository;

import app.lightmove.api.webhook.model.WebhookEndpoint;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint, UUID> {

    List<WebhookEndpoint> findByWorkspaceIdOrderByCreatedAtAsc(UUID workspaceId);

    Optional<WebhookEndpoint> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    long countByWorkspaceId(UUID workspaceId);
}
