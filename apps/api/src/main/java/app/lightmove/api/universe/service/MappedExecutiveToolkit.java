package app.lightmove.api.universe.service;

import app.lightmove.api.candidate.dto.CandidateListCriteria;
import app.lightmove.api.candidate.dto.CandidatesResponse;
import app.lightmove.api.candidate.model.CandidateDossier;
import app.lightmove.api.candidate.service.CandidatePipelineCatalog;
import app.lightmove.api.candidate.service.CandidateService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import app.lightmove.api.triagecompany.model.TriageCompanyMatches;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import app.lightmove.api.universe.model.MappedExecutiveSummary;
import app.lightmove.api.universe.model.MappedExecutives;
import app.lightmove.api.universe.model.UniverseToolContext;
import app.lightmove.api.universe.model.UnmappedCompanies;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Reads the executives this mandate has mapped. Read-only: nothing here files, changes or contacts
 * anyone. Every row leaves through {@link MappedExecutiveSummary} or {@link CandidateDossier}, the two
 * allowlists of what a model may see about a person.
 */
@Service
public class MappedExecutiveToolkit {

    /** Companies one name filter may resolve to — the candidate list refuses more ids than a page holds. */
    private static final int MAX_MATCHED_COMPANIES = 50;

    private final CandidateService candidates;
    private final CandidatePipelineCatalog pipeline;
    private final TriageCompanyReadService triaged;
    private final int maxRows;

    public MappedExecutiveToolkit(CandidateService candidates, CandidatePipelineCatalog pipeline,
                                  TriageCompanyReadService triaged, LightMoveProperties properties) {
        this.candidates = candidates;
        this.pipeline = pipeline;
        this.triaged = triaged;
        this.maxRows = properties.assistant().toolRowLimit();
    }

    public MappedExecutives listMappedExecutives(UniverseToolContext context, String companyName,
                                                 String executiveName, String status, Integer page,
                                                 UniverseToolListener listener) {
        int step = listener.startStep(describeList(companyName, executiveName));
        String asked = blankToNull(status) == null ? null
                : pipeline.catalogOf(context.workspaceId()).byKey(status.strip()).map(found -> found.getStatusKey())
                        .orElse(null);
        int pageAsked = page == null || page < 0 ? 0 : page;

        TriageCompanyMatches named = blankToNull(companyName) == null ? null
                : triaged.named(context.workspaceId(), context.projectId(), companyName.strip(),
                        MAX_MATCHED_COMPANIES);
        List<UUID> companyIds = named == null ? null
                : named.companies().stream().map(TriageCompanyResponse::id).toList();
        CandidatesResponse found = candidates.list(context.workspaceId(), context.projectId(),
                new CandidateListCriteria(companyIds, null, blankToNull(executiveName), null, null,
                        asked, null, null, null, pageAsked, maxRows), context.audience());
        List<MappedExecutiveSummary> executives = found.candidates().stream()
                .map(MappedExecutiveSummary::of)
                .toList();
        listener.finishStep(step, found.totalCount() + (found.totalCount() == 1 ? " executive" : " executives"));
        return new MappedExecutives(found.totalCount(), pageAsked, executives.size(),
                named != null && named.truncated(), executives);
    }

    public Optional<CandidateDossier> readExecutiveProfile(UniverseToolContext context, String candidateId,
                                                           UniverseToolListener listener) {
        int step = listener.startStep("Reading an executive's profile");
        UUID id = uuidOrNull(candidateId);
        try {
            Optional<CandidateDossier> dossier = id == null ? Optional.empty()
                    : candidates.dossierOf(context.workspaceId(), context.projectId(), id);
            listener.finishStep(step, dossier.isEmpty() ? "Not found on this mandate" : dossier.get().fullName());
            return dossier;
        } catch (ApiException refused) {
            if (refused.getCode() != ErrorCode.PERSON_PROCESSING_RESTRICTED) {
                throw refused;
            }
            listener.finishStep(step, "Processing restricted");
            return Optional.empty();
        }
    }

    public UnmappedCompanies companiesWithoutExecutives(UniverseToolContext context, UniverseToolListener listener) {
        int step = listener.startStep("Finding companies with nobody mapped");
        Set<UUID> mapped = candidates.companiesWithExecutivesOf(context.workspaceId(), context.projectId());
        TriageCompanyMatches unmapped = triaged.ofStageExcluding(context.workspaceId(), context.projectId(),
                TriageCompanyStatus.IN_UNIVERSE, mapped, maxRows);
        long inUniverse = triaged.countOfStage(context.workspaceId(), context.projectId(),
                TriageCompanyStatus.IN_UNIVERSE);
        listener.finishStep(step, unmapped.totalCount() + " of " + inUniverse + " with nobody mapped");
        return new UnmappedCompanies(unmapped.totalCount(), inUniverse,
                unmapped.companies().stream().map(TriageCompanyResponse::companyName).toList());
    }

    private static String describeList(String companyName, String executiveName) {
        if (blankToNull(executiveName) != null) {
            return "Looking for " + executiveName.strip();
        }
        return blankToNull(companyName) == null ? "Listing mapped executives"
                : "Listing executives at " + companyName.strip();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static UUID uuidOrNull(String value) {
        try {
            return value == null ? null : UUID.fromString(value.strip());
        } catch (IllegalArgumentException notAnId) {
            return null;
        }
    }
}
