package app.lightmove.api.triagecompany.service;

import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.project.repository.ProjectRepository;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.dto.CompanyStageMoveRequest;
import app.lightmove.api.triagecompany.dto.CompanyStageMovedResponse;
import app.lightmove.api.triagecompany.dto.MoveTriageCompaniesRequest;
import app.lightmove.api.triagecompany.dto.RemoveTriageCompaniesRequest;
import app.lightmove.api.triagecompany.dto.TickedCompaniesRequest;
import app.lightmove.api.triagecompany.dto.TickedExecutivesResponse;
import app.lightmove.api.triagecompany.dto.TriageBulkMoveResponse;
import app.lightmove.api.triagecompany.dto.TriageBulkRemoveResponse;
import app.lightmove.api.triagecompany.model.TriageCompany;
import app.lightmove.api.triagecompany.model.TriageCompanyWorked;
import app.lightmove.api.triagecompany.repository.TriageCompanyRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The companies ticked on a stage page, moved or removed in one request, each through the single path's own step. A
 * company gone, another position's or already at the stage is skipped and counted rather than failing the rest.
 */
@Service
@RequiredArgsConstructor
public class TickedCompaniesService {

    private final ProjectRepository projects;
    private final TriageCompanyRepository triaged;
    private final TriageCompanyService triage;
    private final MappedExecutiveLookup executives;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final LightMoveProperties properties;

    @Transactional
    public TriageBulkMoveResponse move(UUID userId, UUID workspaceId, UUID projectId,
                                       MoveTriageCompaniesRequest request, HttpServletRequest httpRequest) {
        projects.requireInWorkspace(projectId, workspaceId);
        TriageCompanyStatus status = TriageCompanyStatus.require(request.status());
        Map<UUID, CompanyStageMoveRequest> asked = new LinkedHashMap<>();
        request.companies().forEach(move -> asked.putIfAbsent(move.triageCompanyId(), move));
        requireWithinBulkLimit(asked.size());

        List<CompanyStageMovedResponse> moved = new ArrayList<>();
        for (TriageCompany company : triaged.findAllForUpdate(asked.keySet(), projectId)) {
            if (company.getStatus() == status) {
                continue;
            }
            TriageCompanyStatus from = company.getStatus();
            List<UUID> named = asked.get(company.getId()).executiveIds();
            List<UUID> carried = named != null ? List.copyOf(Set.copyOf(named)) : carriedBy(company, status);
            events.publishEvent(new TriageCompanyWorked(projectId, company.getId()));
            triage.moveHeld(company, status, carried, userId);
            audit.projectEvent(ProjectEventType.TRIAGE_COMPANY_MOVED, userId, workspaceId, projectId, httpRequest)
                    .detail("triageCompanyId", company.getId().toString())
                    .detail("status", status.value())
                    .record();
            moved.add(new CompanyStageMovedResponse(company.getId(), from.value(), carried));
        }
        return new TriageBulkMoveResponse(moved, asked.size() - moved.size());
    }

    @Transactional
    public TriageBulkRemoveResponse remove(UUID userId, UUID workspaceId, UUID projectId,
                                           RemoveTriageCompaniesRequest request, HttpServletRequest httpRequest) {
        projects.requireInWorkspace(projectId, workspaceId);
        List<UUID> asked = request.triageCompanyIds().stream().distinct().toList();
        requireWithinBulkLimit(asked.size());

        List<TriageCompany> held = triaged.findAllForUpdate(asked, projectId);
        Map<UUID, Long> mappedAt = executives.executivesAtEach(projectId,
                held.stream().map(TriageCompany::getId).toList());
        long executivesRemoved = mappedAt.values().stream().mapToLong(Long::longValue).sum();
        if (executivesRemoved > request.expectedExecutives()) {
            throw ApiException.withProperty(ErrorCode.TRIAGE_COMPANY_HAS_EXECUTIVES, "count", executivesRemoved);
        }
        held.forEach(company -> triage.removeHeld(company, mappedAt.getOrDefault(company.getId(), 0L), userId,
                workspaceId, httpRequest));
        return new TriageBulkRemoveResponse(held.size(), executivesRemoved, asked.size() - held.size());
    }

    /** What {@link #remove} would take with them, and what a decline carries; another position's count nobody. */
    @Transactional(readOnly = true)
    public TickedExecutivesResponse countExecutives(UUID workspaceId, UUID projectId, TickedCompaniesRequest request) {
        projects.requireInWorkspace(projectId, workspaceId);
        List<UUID> ticked = request.triageCompanyIds().stream().distinct().toList();
        requireWithinBulkLimit(ticked.size());
        return new TickedExecutivesResponse(executives.executivesAtEach(projectId, ticked).values().stream()
                .mapToLong(Long::longValue)
                .sum());
    }

    // A decline takes everyone at the company, as the single Decline and the confirmation's count do; any other move
    // takes those still where the company stood, so someone moved on their own stays (#903).
    private List<UUID> carriedBy(TriageCompany company, TriageCompanyStatus to) {
        return to == TriageCompanyStatus.DECLINED
                ? executives.executiveIdsAt(company.getProjectId(), company.getId())
                : executives.executiveIdsStillAt(company.getProjectId(), company.getId(), company.getStatus());
    }

    private void requireWithinBulkLimit(int ticked) {
        int limit = properties.company().list().bulkAddLimit();
        if (ticked > limit) {
            throw ApiException.userFacing(ErrorCode.TRIAGE_BULK_SCOPE_TOO_LARGE,
                    "You ticked %,d companies. You can change %,d at a time.".formatted(ticked, limit));
        }
    }
}
