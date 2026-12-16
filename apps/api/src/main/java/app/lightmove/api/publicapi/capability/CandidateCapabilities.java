package app.lightmove.api.publicapi.capability;

import static app.lightmove.api.core.capability.CapabilitySurface.ASSISTANT;
import static app.lightmove.api.core.capability.CapabilitySurface.MCP;
import static app.lightmove.api.core.capability.CapabilitySurface.PUBLIC_API;

import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.SaveCandidateRequest;
import app.lightmove.api.candidate.dto.UpdateCandidateStatusRequest;
import app.lightmove.api.candidate.dto.UpdateCandidateTriageStatusRequest;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.capability.Capabilities;
import app.lightmove.api.core.capability.Capability;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.capability.CapabilityRisk;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.publicapi.dto.PublicCandidate;
import app.lightmove.api.publicapi.dto.PublicNewCandidate;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.dto.PublicStatusChange;
import app.lightmove.api.publicapi.service.PublicReadService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * A position's executives, changed through the service the screens change them with, so every rule those apply
 * holds here too. Each answers the executive as the caller now reads them. {@code origin} is the HTTP request where
 * there is one, so the service's own audit line keeps its address.
 */
@Capabilities
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class CandidateCapabilities {

    public static final String CHANGE_STATUS = "candidates.change_status";
    public static final String MOVE_STAGE = "candidates.move_stage";
    public static final String REMOVE = "candidates.remove";
    public static final String ADD = "candidates.add";

    private final CandidateService candidates;
    private final PublicReadService reads;

    @Capability(name = CHANGE_STATUS, scope = ApiKeyScope.CANDIDATES_WRITE,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP, ASSISTANT})
    public Versioned<PublicCandidate> changeStatus(CapabilityCaller caller, UUID projectId, UUID candidateId,
                                                   PublicStatusChange change, @Nullable HttpServletRequest origin) {
        candidates.changeStatus(caller.actorUserId(), caller.workspaceId(), projectId, candidateId,
                new UpdateCandidateStatusRequest(change.status(), change.reasonId(), change.note()), origin);
        return readBack(caller, projectId, candidateId);
    }

    @Capability(name = MOVE_STAGE, scope = ApiKeyScope.CANDIDATES_WRITE,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.UPDATE, surfaces = {PUBLIC_API, MCP, ASSISTANT})
    public Versioned<PublicCandidate> moveStage(CapabilityCaller caller, UUID projectId, UUID candidateId,
                                                PublicStageChange change, @Nullable HttpServletRequest origin) {
        candidates.changeTriageStatus(caller.actorUserId(), caller.workspaceId(), projectId, candidateId,
                new UpdateCandidateTriageStatusRequest(change.stage()), origin);
        return readBack(caller, projectId, candidateId);
    }

    /**
     * Adds an executive as the Add form does: the same duplicate, suppression and held-profile refusals, the person
     * matched into the workspace's people, and their history started. The company, when named, must be this
     * position's.
     */
    @Capability(name = ADD, scope = ApiKeyScope.CANDIDATES_WRITE, action = ProjectAction.WORK_EXECUTE,
            risk = CapabilityRisk.ADDITIVE, surfaces = {PUBLIC_API, MCP})
    public Versioned<PublicCandidate> add(CapabilityCaller caller, UUID projectId, PublicNewCandidate candidate,
                                          @Nullable HttpServletRequest origin) {
        CandidateResponse added = candidates.add(caller.actorUserId(), caller.workspaceId(), projectId,
                SaveCandidateRequest.ofIntegration(candidate.companyId(), candidate.fullName(), candidate.title(),
                        candidate.status(), candidate.linkedinUrl(), candidate.country(), candidate.city()), origin);
        return readBack(caller, projectId, added.id());
    }

    /** Takes this position's research on the person and nothing else: their company and other positions stay. */
    @Capability(name = REMOVE, scope = ApiKeyScope.CANDIDATES_WRITE,
            action = ProjectAction.WORK_EXECUTE, risk = CapabilityRisk.DESTRUCTIVE, surfaces = PUBLIC_API)
    public void remove(CapabilityCaller caller, UUID projectId, UUID candidateId, IfMatch ifMatch,
                       @Nullable HttpServletRequest origin) {
        candidates.remove(caller.actorUserId(), caller.workspaceId(), projectId, candidateId, false, false,
                ifMatch.requiredVersion(), origin);
    }

    private Versioned<PublicCandidate> readBack(CapabilityCaller caller, UUID projectId, UUID candidateId) {
        return new Versioned<>(reads.candidate(CapabilityCallers.readerOf(caller), projectId, candidateId),
                candidates.versionOf(caller.workspaceId(), projectId, candidateId));
    }
}
