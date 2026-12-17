package app.lightmove.api.webhook.service;

import app.lightmove.api.candidate.model.CandidateAdded;
import app.lightmove.api.candidate.model.CandidateStatusChanged;
import app.lightmove.api.candidate.model.CandidateUnmapped;
import app.lightmove.api.core.capability.CapabilityCallContext;
import app.lightmove.api.core.migration.service.ImportContext;
import app.lightmove.api.core.security.apikey.ApiKey;
import app.lightmove.api.core.security.apikey.ApiKeyKind;
import app.lightmove.api.core.security.apikey.ApiKeyRepository;
import app.lightmove.api.core.security.apikey.ApiKeyStatus;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.project.model.Project;
import app.lightmove.api.project.model.ProjectCreated;
import app.lightmove.api.project.repository.ProjectRepository;
import app.lightmove.api.triagecompany.model.TriageCompanyMoved;
import app.lightmove.api.webhook.constant.WebhookEventType;
import app.lightmove.api.webhook.model.WebhookEndpoint;
import app.lightmove.api.webhook.repository.WebhookEndpointRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Turns a domain event into one delivery per endpoint that hears it, written before the change commits and so
 * committed or rolled back with it: an event is never lost to a crash, nor sent for a change that did not happen.
 * A payload names records by id and statuses by key; a note, a document, a task or a contact never rides in one.
 */
@Component
@RequiredArgsConstructor
public class WebhookEventRecorder {

    private final WebhookEndpointRepository endpoints;
    private final WebhookDeliveries deliveries;
    private final IntegrationEvents events;
    private final IntegrationEventReach reach;
    private final ApiKeyRepository apiKeys;
    private final ProjectRepository projects;
    private final UserRepository users;
    private final ObjectMapper json;
    private final Clock clock;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(CandidateStatusChanged changed) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("positionId", changed.projectId());
        data.put("candidateId", changed.candidateId());
        data.put("personId", changed.personId());
        data.put("fromStatus", changed.fromStatus());
        data.put("toStatus", changed.toStatus());
        data.put("toStatusLabel", changed.toLabel());
        data.put("outOfProcess", changed.outOfProcess());
        record(changed.workspaceId(), WebhookEventType.CANDIDATE_STATUS_CHANGED, changed.projectId(),
                changed.changedBy(), data);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(CandidateAdded added) {
        record(added.workspaceId(), WebhookEventType.CANDIDATE_ADDED, added.projectId(), added.addedBy(), Map.of(
                "positionId", added.projectId(), "candidateId", added.candidateId(), "personId", added.personId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(CandidateUnmapped removed) {
        record(removed.workspaceId(), WebhookEventType.CANDIDATE_REMOVED, removed.projectId(), removed.removedBy(),
                Map.of(
                "positionId", removed.projectId(), "candidateId", removed.candidateId(),
                "personId", removed.personId()));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(TriageCompanyMoved moved) {
        if (moved.from() == moved.to()) {
            return;
        }
        UUID workspaceId = cached().workspaceOfProject.computeIfAbsent(moved.projectId(),
                projectId -> projects.findById(projectId).map(Project::getWorkspaceId).orElse(null));
        if (workspaceId == null) {
            return;
        }
        record(workspaceId, WebhookEventType.COMPANY_STAGE_CHANGED, moved.projectId(), moved.movedBy(), Map.of(
                "positionId", moved.projectId(), "companyId", moved.triageCompanyId(),
                "fromStage", moved.from().value(), "toStage", moved.to().value()));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void on(ProjectCreated created) {
        record(created.workspaceId(), WebhookEventType.POSITION_CREATED, created.projectId(), created.createdBy(),
                Map.of(
                "positionId", created.projectId(), "title", created.positionTitle()));
    }

    /** An admin's "Send test event": to one endpoint, whatever it hears about. */
    public void test(WebhookEndpoint endpoint, UUID requestedBy) {
        Instant at = clock.instant();
        UUID eventId = UUID.randomUUID();
        deliveries.enqueue(endpoint.getWorkspaceId(), endpoint.getId(), eventId, WebhookEventType.TEST,
                payload(eventId, WebhookEventType.TEST, endpoint.getWorkspaceId(), requestedBy, at,
                        Map.of("endpointId", endpoint.getId())), at);
    }

    /** Every event goes to the log, which the public feed reads, and to each endpoint that hears it. */
    private void record(UUID workspaceId, WebhookEventType type, UUID positionId, @Nullable UUID actorId,
                        Map<String, Object> data) {
        if (ImportContext.isQuiet()) {
            return;
        }
        Instant at = clock.instant();
        UUID eventId = UUID.randomUUID();
        String payload = payload(eventId, type.value(), workspaceId, actorId, at, data);
        events.append(eventId, workspaceId, type.value(), positionId, at, payload);
        List<WebhookEndpoint> listening = cached().endpointsOf
                .computeIfAbsent(workspaceId, endpoints::findByWorkspaceIdOrderByCreatedAtAsc).stream()
                .filter(endpoint -> endpoint.isActive() && endpoint.hears(type.value()))
                .filter(endpoint -> !endpoint.isKeySubscription() || keyHears(endpoint, type, positionId, at))
                .toList();
        listening.forEach(endpoint -> deliveries.enqueue(workspaceId, endpoint.getId(), eventId, type.value(),
                payload, at));
    }

    /**
     * A key's subscription hears only what its key could read now: a live key, the type's read scope, its own
     * position if it named one, and for a person's key a position they work.
     */
    private boolean keyHears(WebhookEndpoint subscription, WebhookEventType type, UUID positionId, Instant at) {
        if (subscription.getPositionId() != null && !subscription.getPositionId().equals(positionId)) {
            return false;
        }
        ApiKey key = cached().keys.computeIfAbsent(subscription.getApiKeyId(),
                keyId -> apiKeys.findById(keyId).orElse(null));
        if (key == null || key.statusAt(at) != ApiKeyStatus.ACTIVE || !key.holds(type.readScope())) {
            return false;
        }
        if (key.getKind() == ApiKeyKind.SERVICE) {
            return true;
        }
        return cached().reach.computeIfAbsent(key.getOwnerUserId() + ":" + positionId,
                pair -> reach.hears(key.getOwnerUserId(), subscription.getWorkspaceId(), positionId));
    }

    /**
     * What one transaction has already looked up: an import filing a thousand rows, or a move carrying a company's
     * executives, asks for the workspace's endpoints, the actor's kind and a subscription's key once, not per event.
     */
    private static final class Lookups {
        final Map<UUID, List<WebhookEndpoint>> endpointsOf = new HashMap<>();
        final Map<UUID, UUID> workspaceOfProject = new HashMap<>();
        final Map<UUID, Boolean> serviceAccount = new HashMap<>();
        final Map<UUID, ApiKey> keys = new HashMap<>();
        final Map<String, Boolean> reach = new HashMap<>();
    }

    private static final Object LOOKUPS = new Object();

    private static Lookups cached() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return new Lookups();
        }
        Lookups held = (Lookups) TransactionSynchronizationManager.getResource(LOOKUPS);
        if (held == null) {
            Lookups fresh = new Lookups();
            TransactionSynchronizationManager.bindResource(LOOKUPS, fresh);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(LOOKUPS);
                }
            });
            return fresh;
        }
        return held;
    }

    private String payload(UUID eventId, String type, UUID workspaceId, @Nullable UUID actorId, Instant at,
                           Map<String, Object> data) {
        Map<String, Object> actor = new LinkedHashMap<>();
        actor.put("kind", actorId == null ? "SYSTEM" : cached().serviceAccount.computeIfAbsent(actorId,
                id -> users.findById(id).map(User::isServiceAccount).orElse(false)) ? "SERVICE" : "USER");
        actor.put("id", actorId);
        actor.put("via", CapabilityCallContext.current().map(Enum::name).orElse("UNCAVA"));
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("id", eventId);
        event.put("type", type);
        event.put("occurredAt", at.toString());
        event.put("workspaceId", workspaceId);
        event.put("actor", actor);
        event.put("data", new LinkedHashMap<>(data));
        return json.writeValueAsString(event);
    }
}
