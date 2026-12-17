package app.lightmove.api.publicapi.service;

import app.lightmove.api.candidate.dto.ExitReasonResponse;
import app.lightmove.api.candidate.dto.PipelineStageResponse;
import app.lightmove.api.candidate.dto.PipelineStatusResponse;
import app.lightmove.api.candidate.service.ExitReasonService;
import app.lightmove.api.candidate.service.PipelineCatalogService;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.rbac.WorkspaceAccess;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.project.service.ClientService;
import app.lightmove.api.publicapi.dto.PublicClient;
import app.lightmove.api.publicapi.dto.PublicClients;
import app.lightmove.api.publicapi.dto.PublicExitReason;
import app.lightmove.api.publicapi.dto.PublicMember;
import app.lightmove.api.publicapi.dto.PublicMembers;
import app.lightmove.api.publicapi.dto.PublicStatus;
import app.lightmove.api.publicapi.dto.PublicStatuses;
import app.lightmove.api.workspace.model.WorkspaceMember;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The workspace's own vocabulary and people, as the values an integration's pickers offer: the statuses and reasons a
 * status change names, the staff {@code Uncava-On-Behalf-Of} names, and the records a new position is opened under.
 */
@Service
@RequiredArgsConstructor
public class PublicLookupService {

    private final PipelineCatalogService pipeline;
    private final ExitReasonService reasons;
    private final WorkspaceAccess workspaceAccess;
    private final UserRepository users;
    private final ClientService clients;

    /** A status under a retired pipeline stage is retired with it: neither is offered on screen. */
    public PublicStatuses statuses(UUID workspaceId) {
        Map<UUID, String> keysById = new HashMap<>();
        List<PublicStatus> statuses = pipeline.catalog(workspaceId).stages().stream()
                .sorted(Comparator.comparingInt(PipelineStageResponse::position))
                .flatMap(stage -> stage.statuses().stream()
                        .sorted(Comparator.comparingInt(PipelineStatusResponse::position))
                        .map(status -> {
                            keysById.put(status.id(), status.key());
                            return new PublicStatus(status.key(), status.label(), status.outOfProcess(),
                                    status.retired() || stage.retired());
                        }))
                .toList();
        List<PublicExitReason> exitReasons = reasons.catalog(workspaceId).reasons().stream()
                .sorted(Comparator.comparingInt(ExitReasonResponse::position))
                .map(reason -> new PublicExitReason(reason.id(), reason.label(), reason.requiresNote(),
                        reason.retired(), reason.statusIds() == null ? List.of() : reason.statusIds().stream()
                                .map(keysById::get).filter(Objects::nonNull).toList()))
                .toList();
        return new PublicStatuses(statuses, exitReasons);
    }

    @Transactional(readOnly = true)
    public PublicMembers members(UUID workspaceId) {
        List<UUID> staff = workspaceAccess.activeStaff(workspaceId).stream().map(WorkspaceMember::getUserId).toList();
        return new PublicMembers(users.findAllById(staff).stream()
                .sorted(Comparator.comparing(User::getFullName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(user -> new PublicMember(user.getId(), user.getFullName(), user.getEmail(), user.getTitle()))
                .toList());
    }

    public PublicClients clients(UUID workspaceId, @Nullable String nameContains) {
        return new PublicClients(clients.choices(workspaceId, nameContains).stream()
                .map(choice -> new PublicClient(choice.id(), choice.name()))
                .toList());
    }
}
