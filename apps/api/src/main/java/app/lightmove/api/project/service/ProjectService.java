package app.lightmove.api.project.service;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.rbac.ProjectAccess;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.core.security.rbac.ProjectRole;
import app.lightmove.api.core.security.rbac.RbacService;
import app.lightmove.api.core.security.rbac.Role;
import app.lightmove.api.core.security.rbac.WorkspaceAccess;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.core.security.rbac.WorkspaceRole;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.core.text.service.ConfirmationName;
import app.lightmove.api.position.service.PositionService;
import app.lightmove.api.project.constant.ProjectHealth;
import app.lightmove.api.project.constant.ProjectListScope;
import app.lightmove.api.project.constant.ProjectStage;
import app.lightmove.api.project.dto.AttachedRepresentativeResponse;
import app.lightmove.api.project.dto.CreateProjectRequest;
import app.lightmove.api.project.dto.ProjectArchivePreviewResponse;
import app.lightmove.api.project.dto.ProjectResponse;
import app.lightmove.api.project.dto.TeamMemberResponse;
import app.lightmove.api.project.dto.UpdateProjectRequest;
import app.lightmove.api.project.constant.ClientRepStatus;
import app.lightmove.api.project.model.CandidateCountScope;
import app.lightmove.api.project.model.Client;
import app.lightmove.api.project.model.ClientRepresentative;
import app.lightmove.api.project.model.PendingRepresentativeAttachment;
import app.lightmove.api.project.model.PositionVisibility;
import app.lightmove.api.project.model.Project;
import app.lightmove.api.project.model.ProjectArchived;
import app.lightmove.api.project.model.ProjectRestored;
import app.lightmove.api.project.model.ProjectCreated;
import app.lightmove.api.project.model.ProjectMember;
import app.lightmove.api.project.model.ProjectTimeline;
import app.lightmove.api.project.repository.ClientRepository;
import app.lightmove.api.project.repository.ClientRepresentativeRepository;
import app.lightmove.api.project.repository.PendingRepresentativeAttachmentRepository;
import app.lightmove.api.project.repository.ProjectMemberRepository;
import app.lightmove.api.project.repository.ProjectRepository;
import app.lightmove.api.workspace.model.WorkspaceMember;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mandates inside one workspace and their assembled responses; who sits on one is
 * {@link ProjectTeamService}'s. Every load is scoped {@code (id, workspaceId)} with the workspace id
 * taken from the principal, never a request.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectMemberRepository seats;
    private final ClientRepository clients;
    private final ClientRegistrar clientRegistrar;
    private final ClientRepresentativeRepository representatives;
    private final PendingRepresentativeAttachmentRepository pendingAttachments;
    private final PositionService positionService;
    private final ProjectCompanyCounter companyCounter;
    private final ProjectCandidateCounter candidateCounter;
    private final WorkspaceAccess access;
    private final ProjectAccess projectAccess;
    private final RbacService rbac;
    private final UserRepository users;
    private final AuditService audit;
    private final ProjectOutreachCounter outreachCounter;
    private final ProjectTaskCounter taskCounter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * The positions the caller may see: every one for a holder of {@code PROJECT_BROWSE_ALL}, otherwise only those
     * they hold a seat on. A pure client is never shown an archived position, whatever the scope asked.
     */
    @Transactional(readOnly = true)
    public List<ProjectResponse> list(UUID userId, UUID workspaceId, ProjectListScope scope) {
        WorkspaceMember member = access.requireActiveMember(userId, workspaceId);
        boolean pureClient = access.isPureClient(member.getId());
        List<Project> all = scope == ProjectListScope.WITH_ARCHIVED && !pureClient
                ? projects.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId)
                : projects.findByWorkspaceIdAndArchivedAtIsNullOrderByCreatedAtDesc(workspaceId);
        if (all.isEmpty()) {
            return List.of();
        }
        PositionVisibility visibility = visibilityOf(member, pureClient, userId, workspaceId);
        all = all.stream().filter(project -> visibility.admits(project.getId())).toList();
        if (all.isEmpty()) {
            return List.of();
        }
        Set<UUID> readAsClient = projectAccess.projectsReadAsClient(userId, workspaceId,
                all.stream().map(Project::getId).toList());
        Assembly assembly = assemblyFor(workspaceId, all, readAsClient);
        return all.stream()
                .map(project -> toResponse(project, assembly, !readAsClient.contains(project.getId())))
                .toList();
    }

    /** Every position for a holder of {@code PROJECT_BROWSE_ALL}; otherwise the ones the caller holds a seat on. */
    @Transactional(readOnly = true)
    public PositionVisibility visibilityOf(UUID userId, UUID workspaceId) {
        WorkspaceMember member = access.requireActiveMember(userId, workspaceId);
        return visibilityOf(member, access.isPureClient(member.getId()), userId, workspaceId);
    }

    private PositionVisibility visibilityOf(WorkspaceMember member, boolean pureClient, UUID userId, UUID workspaceId) {
        if (!pureClient && access.holdsAction(userId, workspaceId, WorkspaceAction.PROJECT_BROWSE_ALL)) {
            return PositionVisibility.everyPosition();
        }
        return PositionVisibility.seatedOn(seats.findByMemberId(member.getId()).stream()
                .map(ProjectMember::getProjectId).collect(Collectors.toSet()));
    }

    /** The client drawer's mandates, fully assembled. The registry is staff's, so every count is whole. */
    @Transactional(readOnly = true)
    public List<ProjectResponse> listForClient(UUID workspaceId, UUID clientId) {
        List<Project> forClient = projects.findByWorkspaceIdAndClientIdOrderByCreatedAtDesc(workspaceId, clientId);
        if (forClient.isEmpty()) {
            return List.of();
        }
        Assembly assembly = assemblyFor(workspaceId, forClient, Set.of());
        return forClient.stream().map(project -> toResponse(project, assembly)).toList();
    }

    /** Every live mandate of the workspace, seat or none: a workspace API key's list. */
    @Transactional(readOnly = true)
    public List<ProjectResponse> listInWorkspace(UUID workspaceId) {
        List<Project> all = projects.findByWorkspaceIdAndArchivedAtIsNullOrderByCreatedAtDesc(workspaceId);
        if (all.isEmpty()) {
            return List.of();
        }
        Assembly assembly = assemblyFor(workspaceId, all, Set.of());
        return all.stream().map(project -> toResponse(project, assembly)).toList();
    }

    /** Every mandate the workspace ever ran, archived ones included: the export of the whole workspace. */
    @Transactional(readOnly = true)
    public List<ProjectResponse> listEveryInWorkspace(UUID workspaceId) {
        List<Project> all = projects.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId);
        if (all.isEmpty()) {
            return List.of();
        }
        Assembly assembly = assemblyFor(workspaceId, all, Set.of());
        return all.stream().map(project -> toResponse(project, assembly)).toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(UUID workspaceId, UUID projectId, ProjectAudience audience) {
        return responseFor(workspaceId, projects.requireInWorkspace(projectId, workspaceId), audience);
    }

    @Transactional(readOnly = true)
    public List<TeamMemberResponse> teamOf(UUID workspaceId, UUID projectId) {
        Project project = projects.requireInWorkspace(projectId, workspaceId);
        return responseFor(workspaceId, project, ProjectAudience.STAFF).team();
    }

    /**
     * The creator is the mandate's LEAD from birth; handover is an ordinary seat change. A client made with the
     * position is recorded last, once nothing can refuse the position, since its audit line commits on its own.
     */
    @Transactional
    public ProjectResponse create(UUID userId, UUID workspaceId, CreateProjectRequest request,
                                  HttpServletRequest httpRequest) {
        WorkspaceMember creator = access.requireActiveMember(userId, workspaceId);
        ProjectTimeline timeline = ProjectTimeline.resolve(request.projectType(), request.startDate(),
                request.deliveryDate(), request.mappingTargetDate());
        Client client = clientFor(userId, workspaceId, request);

        Project project = projects.save(Project.create(workspaceId, client.getId(),
                request.positionTitle(), request.targetDate(), request.projectType(), timeline, userId));
        seats.save(ProjectMember.of(project.getId(), creator.getId(),
                rbac.projectRoles(EnumSet.of(ProjectRole.LEAD)), userId));
        positionService.seedFor(workspaceId, project.getId(), project.getPositionTitle(),
                client.getHqCountry());

        log.info("User {} created project {} in workspace {}", userId, project.getId(), workspaceId);
        if (request.newClient() != null) {
            clientRegistrar.recordCreated(userId, workspaceId, client, httpRequest);
        }
        audit.projectEvent(ProjectEventType.PROJECT_CREATED, userId, workspaceId, project.getId(), httpRequest)
                .detail("position", project.getPositionTitle())
                .detail("type", project.getProjectType().name())
                .record();
        events.publishEvent(new ProjectCreated(workspaceId, project.getId(), project.getPositionTitle(), userId));

        return responseFor(workspaceId, project, ProjectAudience.STAFF);
    }

    @Transactional
    public ProjectResponse update(UUID userId, UUID workspaceId, UUID projectId,
                                  UpdateProjectRequest request, HttpServletRequest httpRequest) {
        Project project = projects.requireInWorkspace(projectId, workspaceId);

        if (request.targetDate() != null) {
            project.setTargetDate(request.targetDate());
        }

        audit.projectEvent(ProjectEventType.PROJECT_UPDATED, userId, workspaceId, projectId, httpRequest)
                .record();

        return responseFor(workspaceId, project, ProjectAudience.STAFF);
    }

    /** What an archive would touch, for the warning the lead reads before typing the title. */
    @Transactional(readOnly = true)
    public ProjectArchivePreviewResponse archivePreview(UUID workspaceId, UUID projectId) {
        projects.requireInWorkspace(projectId, workspaceId);
        return new ProjectArchivePreviewResponse(outreachCounter.countLiveRuns(projectId),
                taskCounter.countOpen(projectId));
    }

    /**
     * Puts the position away: out of every list, its live outreach stopped in this transaction, each stopped run
     * its own audited line. The typed title is checked here, not only in the browser. The row is locked, so a
     * second archive waits, then changes nothing and records nothing.
     */
    @Transactional
    public ProjectResponse archive(UUID userId, UUID workspaceId, UUID projectId, String confirmName,
                                   HttpServletRequest httpRequest) {
        Project project = projects.lockToArchive(projectId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (!ConfirmationName.matches(project.getPositionTitle(), confirmName)) {
            throw ApiException.of(ErrorCode.ARCHIVE_NAME_MISMATCH);
        }
        Instant archivedAt = clock.instant();
        if (project.archive(userId, archivedAt)) {
            events.publishEvent(new ProjectArchived(workspaceId, projectId, userId, archivedAt));
            log.info("User {} archived project {} in workspace {}", userId, projectId, workspaceId);
            audit.projectEvent(ProjectEventType.PROJECT_ARCHIVED, userId, workspaceId, projectId, httpRequest)
                    .detail("position", project.getPositionTitle())
                    .record();
        }
        return responseFor(workspaceId, project, ProjectAudience.STAFF);
    }

    /** Back in every list; runs the archive stopped stay stopped. Never under an archived business unit. */
    @Transactional
    public ProjectResponse restore(UUID userId, UUID workspaceId, UUID projectId, HttpServletRequest httpRequest) {
        Project project = projects.lockToArchive(projectId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (project.isArchived()) {
            requireLiveClient(project.getClientId(), workspaceId);
        }
        if (project.restore()) {
            events.publishEvent(new ProjectRestored(workspaceId, projectId, userId));
            log.info("User {} restored project {} in workspace {}", userId, projectId, workspaceId);
            audit.projectEvent(ProjectEventType.PROJECT_RESTORED, userId, workspaceId, projectId, httpRequest)
                    .detail("position", project.getPositionTitle())
                    .record();
        }
        return responseFor(workspaceId, project, ProjectAudience.STAFF);
    }

    /**
     * Made in this transaction when the request names a new one, so a position refused after it leaves no record
     * behind: the New position modal once created the record in a request of its own, and a refused position kept it.
     */
    private Client clientFor(UUID userId, UUID workspaceId, CreateProjectRequest request) {
        if (request.clientId() == null && request.newClient() == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "clientId", "Choose who the position is for");
        }
        if (request.clientId() != null && request.newClient() != null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "clientId",
                    "Choose an existing client or name a new one, not both");
        }
        if (request.clientId() != null) {
            return requireLiveClient(request.clientId(), workspaceId);
        }
        access.requireAction(userId, workspaceId, WorkspaceAction.CLIENT_RECORD_MANAGE);
        return clientRegistrar.register(userId, workspaceId, request.newClient().details());
    }

    /** Shares the archive's lock on the record, so an archive deciding on it now sees this position, or refuses it. */
    private Client requireLiveClient(UUID clientId, UUID workspaceId) {
        Client client = clients.lockToOpenPositionUnder(clientId, workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (client.isArchived()) {
            throw ApiException.of(ErrorCode.CLIENT_ARCHIVED);
        }
        return client;
    }

    /**
     * One mandate, fully assembled. A write answers with it as staff, since every write's gate is a staff
     * action; a client seat's counts leave out the executives hidden from the client.
     */
    public ProjectResponse responseFor(UUID workspaceId, Project project, ProjectAudience audience) {
        return toResponse(project, assemblyFor(workspaceId, List.of(project),
                audience.clientVisibleOnly() ? Set.of(project.getId()) : Set.of()));
    }

    private Assembly assemblyFor(UUID workspaceId, List<Project> forProjects, Set<UUID> readAsClient) {
        List<UUID> ids = forProjects.stream().map(Project::getId).toList();
        CandidateCountScope executives = new CandidateCountScope(workspaceId, ids, readAsClient);
        Map<UUID, List<ProjectMember>> seatsByProject = seats.findByProjectIdIn(ids).stream()
                .collect(Collectors.groupingBy(ProjectMember::getProjectId));

        Map<UUID, WorkspaceMember> memberById = access.activeMembers(workspaceId).stream()
                .collect(Collectors.toMap(WorkspaceMember::getId, Function.identity()));
        Map<UUID, User> userById = new HashMap<>(users
                .findAllById(memberById.values().stream().map(WorkspaceMember::getUserId).toList())
                .stream()
                .collect(Collectors.toMap(User::getId, Function.identity())));
        List<UUID> formerArchivers = forProjects.stream().map(Project::getArchivedBy)
                .filter(archiver -> archiver != null && !userById.containsKey(archiver)).distinct().toList();
        if (!formerArchivers.isEmpty()) {
            users.findAllById(formerArchivers).forEach(user -> userById.put(user.getId(), user));
        }
        Map<UUID, Client> clientById = clients.findByWorkspaceIdOrderByNameAsc(workspaceId).stream()
                .collect(Collectors.toMap(Client::getId, Function.identity()));

        List<UUID> clientIds = forProjects.stream().map(Project::getClientId).distinct().toList();
        Map<UUID, List<ClientRepresentative>> repsByClientId = representatives
                .findByWorkspaceIdAndClientIdIn(workspaceId, clientIds).stream()
                .collect(Collectors.groupingBy(ClientRepresentative::getClientId));
        Map<UUID, Set<UUID>> pendingRepIdsByProjectId = pendingAttachments.findByProjectIdIn(ids).stream()
                .collect(Collectors.groupingBy(PendingRepresentativeAttachment::getProjectId,
                        Collectors.mapping(PendingRepresentativeAttachment::getRepresentativeId,
                                Collectors.toSet())));

        return new Assembly(seatsByProject, memberById, userById, clientById,
                repsByClientId, pendingRepIdsByProjectId, companyCounter.countByProject(ids),
                candidateCounter.countByProject(executives), candidateCounter.countMappedByProject(executives),
                candidateCounter.countEngagedByProject(executives),
                candidateCounter.countMappedCompaniesByProject(executives),
                candidateCounter.countReachedOutByProject(executives), LocalDate.now());
    }

    private ProjectResponse toResponse(Project project, Assembly assembly) {
        return toResponse(project, assembly, null);
    }

    private ProjectResponse toResponse(Project project, Assembly assembly, Boolean viewerCanWork) {
        List<TeamMemberResponse> team = assembly.seatsByProject()
                .getOrDefault(project.getId(), List.of()).stream()
                .flatMap(seat -> {
                    WorkspaceMember member = assembly.memberById().get(seat.getMemberId());
                    if (member == null) {
                        return Stream.<TeamMemberResponse>empty();
                    }
                    User user = assembly.userById().get(member.getUserId());
                    return Stream.of(new TeamMemberResponse(
                            member.getId(), member.getUserId(),
                            user == null ? "" : user.getFullName(),
                            user == null ? null : user.getAvatarUrl(),
                            names(member.getRoles(), WorkspaceRole::valueOf),
                            names(seat.getRoles(), ProjectRole::valueOf)));
                })
                // Sorted here, or the Team & access table reshuffles between fetches.
                .sorted(Comparator.comparing(TeamMemberResponse::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<AttachedRepresentativeResponse> attachedRepresentatives = attachedRepresentativesOf(project, assembly);

        long companies = assembly.companyCountByProject().getOrDefault(project.getId(), 0L);
        long mappedCompanies = assembly.mappedCompanyCountByProject().getOrDefault(project.getId(), 0L);
        ProjectStage stage = ProjectStage.reached(project.getStage(), companies, mappedCompanies,
                assembly.reachedOutCountByProject().getOrDefault(project.getId(), 0L));

        Client client = assembly.clientById().get(project.getClientId());
        User archiver = project.getArchivedBy() == null ? null : assembly.userById().get(project.getArchivedBy());
        return new ProjectResponse(
                project.getId(), project.getClientId(),
                client == null ? "" : client.getName(),
                client == null ? null : client.getLogoUrl(),
                project.getPositionTitle(), stage,
                ProjectHealth.derive(stage, project.deadline(), assembly.today()),
                project.getTargetDate(), project.getProjectType(), project.getStartDate(),
                project.getDeliveryDate(), project.getMappingTargetDate(), team, attachedRepresentatives,
                companies,
                assembly.candidateCountByProject().getOrDefault(project.getId(), 0L),
                assembly.mappedCandidateCountByProject().getOrDefault(project.getId(), 0L),
                assembly.engagedCountByProject().getOrDefault(project.getId(), 0L),
                mappedCompanies,
                project.getCreatedAt(),
                project.getArchivedAt(),
                archiver == null ? null : archiver.getFullName(),
                viewerCanWork);
    }

    private List<AttachedRepresentativeResponse> attachedRepresentativesOf(Project project, Assembly assembly) {
        // Seated wins over a stale pending row; the status is the attachment's, not the registry's.
        // So whoever builds revocation must drop the CLIENT seat and pending row, not just flip the
        // registry status — or a REVOKED representative reads "Active" here.
        Set<UUID> clientSeatUserIds = assembly.seatsByProject()
                .getOrDefault(project.getId(), List.of()).stream()
                .filter(seat -> seat.getRoles().stream().anyMatch(role -> role.is(ProjectRole.CLIENT)))
                .map(seat -> assembly.memberById().get(seat.getMemberId()))
                .filter(Objects::nonNull)
                .map(WorkspaceMember::getUserId)
                .collect(Collectors.toSet());
        Set<UUID> pendingRepIds = assembly.pendingRepIdsByProjectId()
                .getOrDefault(project.getId(), Set.of());
        return assembly.repsByClientId()
                .getOrDefault(project.getClientId(), List.of()).stream()
                .filter(rep -> (rep.getUserId() != null && clientSeatUserIds.contains(rep.getUserId()))
                        || pendingRepIds.contains(rep.getId()))
                .sorted(Comparator.comparing(ClientRepresentative::getCreatedAt))
                .map(rep -> {
                    boolean seated = rep.getUserId() != null
                            && clientSeatUserIds.contains(rep.getUserId());
                    User account = seated ? assembly.userById().get(rep.getUserId()) : null;
                    return new AttachedRepresentativeResponse(
                            rep.getId(), rep.getFullName(), rep.getPosition(), rep.getEmail(),
                            account == null ? null : account.getAvatarUrl(),
                            seated ? ClientRepStatus.ACTIVE : ClientRepStatus.INVITED);
                })
                .toList();
    }

    private static <E extends Enum<E>> List<E> names(Set<Role> roles, Function<String, E> valueOf) {
        return roles.stream()
                .map(Role::getName)
                .sorted(Comparator.naturalOrder())
                .map(valueOf)
                .toList();
    }

    private record Assembly(Map<UUID, List<ProjectMember>> seatsByProject,
                            Map<UUID, WorkspaceMember> memberById,
                            Map<UUID, User> userById,
                            Map<UUID, Client> clientById,
                            Map<UUID, List<ClientRepresentative>> repsByClientId,
                            Map<UUID, Set<UUID>> pendingRepIdsByProjectId,
                            Map<UUID, Long> companyCountByProject,
                            Map<UUID, Long> candidateCountByProject,
                            Map<UUID, Long> mappedCandidateCountByProject,
                            Map<UUID, Long> engagedCountByProject,
                            Map<UUID, Long> mappedCompanyCountByProject,
                            Map<UUID, Long> reachedOutCountByProject,
                            LocalDate today) {
    }
}
