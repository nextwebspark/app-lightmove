package app.lightmove.api.publicapi.service;

import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.project.service.ProjectLookup;
import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.publicapi.dto.PublicHandoff;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Component;

/** A {@link HandoffAction}'s link, built only once the record it names is found on this workspace's position. */
@Component
@NamedInterface(name = "api", propagate = false)
public class HandoffLinks {

    private final HandoffUrls urls;
    private final ProjectLookup projects;
    private final CandidateService candidates;
    private final TriageCompanyReadService companies;

    public HandoffLinks(LightMoveProperties properties, ProjectLookup projects, CandidateService candidates,
                        TriageCompanyReadService companies) {
        this.urls = new HandoffUrls(properties.web().baseUrl());
        this.projects = projects;
        this.candidates = candidates;
        this.companies = companies;
    }

    public PublicHandoff linkFor(UUID workspaceId, UUID projectId, HandoffAction action, @Nullable UUID candidateId,
                                 @Nullable UUID companyId) {
        TriageCompanyStatus stage = null;
        switch (action.target()) {
            case POSITION -> projects.requireInWorkspace(projectId, workspaceId);
            case EXECUTIVE -> candidates.requireCandidate(workspaceId, projectId, required(candidateId, "candidateId"));
            case COMPANY -> stage = TriageCompanyStatus.fromValue(
                    companies.get(workspaceId, projectId, required(companyId, "companyId")).status());
        }
        return new PublicHandoff(action.value(), action.label(),
                urls.url(action, projectId, candidateId, companyId, stage));
    }

    private static UUID required(@Nullable UUID id, String field) {
        if (id == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, field, "This action names the record it opens");
        }
        return id;
    }
}
