package app.lightmove.api.publicapi.service;

import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.project.repository.ProjectRepository;
import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.publicapi.dto.PublicHandoff;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * The SPA's addresses for a {@link HandoffAction}, in one place: {@code apps/web/src/app/routes.tsx} and the drawer's
 * {@code ?candidate=…&section=…} companions are what they must open. A link is built only for a record of the
 * position, so it never confirms that another position's executive or company exists.
 */
@Component
public class HandoffLinks {

    private final String baseUrl;
    private final @Nullable ProjectRepository projects;
    private final @Nullable CandidateService candidates;
    private final @Nullable TriageCompanyReadService companies;

    @Autowired
    public HandoffLinks(LightMoveProperties properties, ProjectRepository projects, CandidateService candidates,
                        TriageCompanyReadService companies) {
        this.baseUrl = properties.web().baseUrl();
        this.projects = projects;
        this.candidates = candidates;
        this.companies = companies;
    }

    private HandoffLinks(String baseUrl) {
        this.baseUrl = baseUrl;
        this.projects = null;
        this.candidates = null;
        this.companies = null;
    }

    /** The addresses alone, for a test that pins them. */
    public static HandoffLinks at(String baseUrl) {
        return new HandoffLinks(baseUrl);
    }

    /** The link, once the record it names is found on this workspace's position. */
    public PublicHandoff linkFor(UUID workspaceId, UUID projectId, HandoffAction action, @Nullable UUID candidateId,
                                 @Nullable UUID companyId) {
        TriageCompanyStatus stage = null;
        switch (action.target()) {
            case POSITION -> requireNonNull(projects).requireInWorkspace(projectId, workspaceId);
            case EXECUTIVE -> requireNonNull(candidates).requireCandidate(workspaceId, projectId,
                    required(candidateId, "candidateId"));
            case COMPANY -> stage = TriageCompanyStatus.fromValue(requireNonNull(companies)
                    .get(workspaceId, projectId, required(companyId, "companyId")).status());
        }
        return new PublicHandoff(action.value(), action.label(), url(action, projectId, candidateId, companyId, stage));
    }

    public String url(HandoffAction action, UUID projectId, @Nullable UUID candidateId, @Nullable UUID companyId,
                      @Nullable TriageCompanyStatus stage) {
        String position = baseUrl + "/projects/" + projectId;
        return switch (action) {
            case OPEN_POSITION -> position;
            case OPEN_EXECUTIVE, REMOVE_EXECUTIVE -> executive(position, candidateId, null);
            case SEND_EMAIL -> executive(position, candidateId, "outreach");
            case BOOK_MEETING -> executive(position, candidateId, "meetings");
            case FIND_CONTACT -> executive(position, candidateId, "contact");
            case OPEN_COMPANY -> position + "/companies/" + slugOf(stage) + "?company=" + companyId;
            case ENROL_IN_SEQUENCE -> position + "/outreach/sequences";
            case IMPORT_SPREADSHEET -> position + "/companies/universe?import=1";
        };
    }

    /** The executive's drawer on the position's pipeline, opened at one of its parts. */
    private static String executive(String position, @Nullable UUID candidateId, @Nullable String section) {
        String drawer = position + "/pipeline?candidate=" + candidateId;
        return section == null ? drawer : drawer + "&section=" + section;
    }

    /** The SPA's stage slugs ({@code triageStages.ts}). */
    private static String slugOf(@Nullable TriageCompanyStatus stage) {
        return stage == null ? "universe" : switch (stage) {
            case IN_UNIVERSE -> "universe";
            case SHORTLISTED -> "shortlisted";
            case DECLINED -> "declined";
        };
    }

    private static UUID required(@Nullable UUID id, String field) {
        if (id == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, field, "This action names the record it opens");
        }
        return id;
    }

    private static <T> T requireNonNull(@Nullable T dependency) {
        if (dependency == null) {
            throw new IllegalStateException("Built with addresses only");
        }
        return dependency;
    }
}
