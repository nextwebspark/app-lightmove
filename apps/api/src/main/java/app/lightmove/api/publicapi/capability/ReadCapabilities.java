package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.publicapi.dto.PublicCandidate;
import app.lightmove.api.publicapi.dto.PublicCompany;
import app.lightmove.api.publicapi.dto.PublicCompanyDetail;
import app.lightmove.api.publicapi.dto.PublicPage;
import app.lightmove.api.publicapi.dto.PublicPositionSummary;
import app.lightmove.api.publicapi.dto.PublicProject;
import app.lightmove.api.publicapi.dto.PublicUniverse;
import app.lightmove.api.publicapi.service.PublicReadService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * The public reads behind the same gate as every write: the scope, then the caller's {@code WORK_VIEW} on the
 * position (a workspace key: the position is its workspace's). Each reads through {@link PublicReadService}, which
 * narrows every row to its public shape; the surface writes the audit line that counts the rows leaving.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class ReadCapabilities {

    private final PublicReadService reads;

    @Capability(name = "projects.list", scope = ApiKeyScope.PROJECTS_READ,
            workspaceAction = WorkspaceAction.PROJECT_BROWSE, risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicPage<PublicProject> projects(CapabilityCaller caller, @Nullable String title, @Nullable Integer page,
                                              @Nullable Integer size) {
        return reads.projects(CapabilityCallers.readerOf(caller), title, page, size);
    }

    @Capability(name = "projects.get", scope = ApiKeyScope.PROJECTS_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicProject project(CapabilityCaller caller, UUID projectId) {
        return reads.project(CapabilityCallers.readerOf(caller), projectId);
    }

    @Capability(name = "projects.summary", scope = ApiKeyScope.PROJECTS_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicPositionSummary summary(CapabilityCaller caller, UUID projectId) {
        return reads.summary(CapabilityCallers.readerOf(caller), projectId);
    }

    @Capability(name = "companies.list", scope = ApiKeyScope.COMPANIES_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicPage<PublicCompany> companies(CapabilityCaller caller, UUID projectId, @Nullable String stage,
                                               @Nullable Integer page, @Nullable Integer size) {
        return reads.companies(CapabilityCallers.readerOf(caller), projectId, stage, page, size);
    }

    /** The company, and its executives only for a caller who may read executives. */
    @Capability(name = "companies.get", scope = ApiKeyScope.COMPANIES_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicCompanyDetail company(CapabilityCaller caller, UUID projectId, UUID companyId, @Nullable Integer page,
                                       @Nullable Integer size) {
        return reads.company(CapabilityCallers.readerOf(caller), projectId, companyId, page, size);
    }

    @Capability(name = "candidates.list", scope = ApiKeyScope.CANDIDATES_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicPage<PublicCandidate> candidates(CapabilityCaller caller, UUID projectId, @Nullable String status,
                                                  @Nullable UUID companyId, @Nullable String query,
                                                  @Nullable String stage, @Nullable Integer page,
                                                  @Nullable Integer size) {
        return reads.candidates(CapabilityCallers.readerOf(caller), projectId, status, companyId, query, stage, page,
                size);
    }

    /** The executive and the version a removal names in {@code If-Match}. */
    @Capability(name = "candidates.get", scope = ApiKeyScope.CANDIDATES_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public Versioned<PublicCandidate> candidate(CapabilityCaller caller, UUID projectId, UUID candidateId) {
        var reader = CapabilityCallers.readerOf(caller);
        return new Versioned<>(reads.candidate(reader, projectId, candidateId),
                reads.candidateVersion(reader, projectId, candidateId));
    }

    @Capability(name = "universe.get", scope = ApiKeyScope.COMPANIES_READ, alsoScopes = ApiKeyScope.CANDIDATES_READ,
            action = ProjectAction.WORK_VIEW, risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicUniverse universe(CapabilityCaller caller, UUID projectId, @Nullable String stage) {
        return reads.universe(CapabilityCallers.readerOf(caller), projectId, stage);
    }
}
