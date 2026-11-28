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
import app.lightmove.api.publicapi.dto.PublicCompany;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.service.PublicReadService;
import app.lightmove.api.triagecompany.dto.UpdateTriageCompanyRequest;
import app.lightmove.api.triagecompany.service.TriageCompanyService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/** A position's companies, changed through the service the screens change them with. */
@Capabilities
@RequiredArgsConstructor
public class CompanyCapabilities {

    public static final String MOVE_STAGE = "companies.move_stage";

    private final TriageCompanyService companies;
    private final PublicReadService reads;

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
