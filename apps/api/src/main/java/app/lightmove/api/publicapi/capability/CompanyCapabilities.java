package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.ASSISTANT;
import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.publicapi.dto.PublicCompaniesAdded;
import app.lightmove.api.publicapi.dto.PublicCompany;
import app.lightmove.api.publicapi.dto.PublicMarketCompanies;
import app.lightmove.api.publicapi.dto.PublicMarketCompany;
import app.lightmove.api.publicapi.dto.PublicNewCompanies;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.service.PublicReadService;
import app.lightmove.api.universe.dto.CompanySuggestion;
import app.lightmove.api.universe.service.CompanySuggestionSearch;
import app.lightmove.api.triagecompany.constant.TriageCompanySource;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.dto.AddSelectedTriageCompaniesRequest;
import app.lightmove.api.triagecompany.dto.TriageBulkAddResponse;
import app.lightmove.api.triagecompany.dto.UpdateTriageCompanyRequest;
import app.lightmove.api.triagecompany.model.MandateStages;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import app.lightmove.api.triagecompany.service.TriageCompanyService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/** A position's companies, changed through the service the screens change them with. */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class CompanyCapabilities {

    public static final String MOVE_STAGE = "companies.move_stage";
    public static final String SEARCH_MARKET = "companies.search_market";
    public static final String ADD = "companies.add";

    /** The fewest characters a market search reads, as the company picker's. */
    private static final int MIN_QUERY = 2;
    private static final int MAX_RESULTS = 25;

    private final TriageCompanyService companies;
    private final TriageCompanyReadService companyReads;
    private final CompanySuggestionSearch market;
    private final PublicReadService reads;

    /**
     * The market's companies by name, for this position: each marked with the stage the position already holds it
     * at, so a caller adds only what is new. The market is the workspace's reference data; asking it through a
     * position needs only that position's read.
     */
    @Capability(name = SEARCH_MARKET, scope = ApiKeyScope.COMPANIES_READ, action = ProjectAction.WORK_VIEW,
            risk = CapabilityRisk.READ, surfaces = {PUBLIC_API, MCP})
    public PublicMarketCompanies searchMarket(CapabilityCaller caller, UUID projectId, String query,
                                              @Nullable Integer limit) {
        int size = limit == null ? 10 : Math.clamp(limit, 1, MAX_RESULTS);
        List<CompanySuggestion> found = market.suggest(query == null ? "" : query, size, MIN_QUERY);
        MandateStages held = companyReads.stagesOf(caller.workspaceId(), projectId,
                found.stream().map(CompanySuggestion::apolloAccountId).toList(), List.of());
        return new PublicMarketCompanies(found.stream()
                .map(company -> {
                    TriageCompanyStatus stage = held.stageOf(company.apolloAccountId(), company.companyName());
                    return PublicMarketCompany.of(company, stage == null ? null : stage.value());
                })
                .toList());
    }

    /**
     * Files market companies into the position, as ticking them on Strategy does: one already held, gone from the
     * market or off-limits is skipped and counted, never refiled.
     */
    @Capability(name = ADD, scope = ApiKeyScope.COMPANIES_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public PublicCompaniesAdded add(CapabilityCaller caller, UUID projectId, PublicNewCompanies request,
                                    @Nullable HttpServletRequest origin) {
        TriageBulkAddResponse filed = companies.addSelected(caller.actorUserId(), caller.workspaceId(), projectId,
                new AddSelectedTriageCompaniesRequest(request.apolloAccountIds().stream().distinct().toList(),
                        request.stage()), TriageCompanySource.STRATEGY, origin);
        return new PublicCompaniesAdded(filed.added(), filed.skipped());
    }

    /** Carries the executives still at the company's old stage with it, as a drag on the Companies board does. */
    @Capability(name = MOVE_STAGE, scope = ApiKeyScope.COMPANIES_WRITE,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP, ASSISTANT})
    public PublicCompany moveStage(CapabilityCaller caller, UUID projectId, UUID companyId, PublicStageChange change,
                                   @Nullable HttpServletRequest origin) {
        companies.update(caller.actorUserId(), caller.workspaceId(), projectId, companyId,
                new UpdateTriageCompanyRequest(change.stage(), null, null), origin);
        return reads.companyOf(CapabilityCallers.readerOf(caller), projectId, companyId);
    }
}
