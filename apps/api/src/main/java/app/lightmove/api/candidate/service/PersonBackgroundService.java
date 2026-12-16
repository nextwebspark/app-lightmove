package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ContactSource;
import app.lightmove.api.candidate.constant.Gender;
import app.lightmove.api.candidate.constant.LocalNational;
import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.dto.PersonBackgroundResponse;
import app.lightmove.api.candidate.dto.UpdatePersonBackgroundRequest;
import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.ImportedBackground;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonDemographics;
import app.lightmove.api.candidate.model.RetiredInference;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.core.constant.ApiValueEnum;
import app.lightmove.api.common.location.service.Nationalities;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.stream.ProjectStreamKind;
import app.lightmove.api.core.stream.ProjectStreamPublisher;
import app.lightmove.api.project.service.ProjectLookup;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An executive's background — local-national status, citizenship and gender — is the team's record and never a guess
 * (#1468). It is read and written here, under a position's {@code WORK_EXECUTE}, and never rides
 * {@code CandidateResponse}, which a client seat reads; a report counts it through {@link #confirmedOf}.
 */
@Service
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class PersonBackgroundService {

    private static final int IDS_PER_QUERY = 1000;

    private final ProjectLookup projects;
    private final CandidateRepository candidates;
    private final PersonActivityRecorder activity;
    private final ProjectStreamPublisher stream;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PersonBackgroundResponse backgroundOf(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        return responseOf(candidates.requireInProject(candidateId, projectId).getPerson());
    }

    /** The Background section's save: each of the three replaces what is held, on the version it opened with. */
    @Transactional
    public PersonBackgroundResponse record(UUID userId, UUID workspaceId, UUID projectId, UUID candidateId,
                                           UpdatePersonBackgroundRequest request, HttpServletRequest httpRequest) {
        projects.requireInWorkspace(projectId, workspaceId);
        Candidate candidate = candidates.requireInProject(candidateId, projectId);
        if (candidate.getPerson().getVersion() != request.version()) {
            throw ApiException.of(ErrorCode.PERSON_BACKGROUND_STALE);
        }
        write(candidate, userId,
                ApiValueEnum.parse(LocalNational.class, request.localNational(), null, "local-national status"),
                nationalityOf(request.nationality()),
                ApiValueEnum.parse(Gender.class, request.gender(), null, "gender"), ContactSource.MANUAL, httpRequest);
        candidates.flush();
        return responseOf(candidate.getPerson());
    }

    /**
     * An import's rows laid over what is held, as an import overlays every other field: a blank cell keeps the stored
     * value, and no cell clears one. One read for every row, not two per row, in sheet order, so a person on two rows
     * keeps the later. Each {@code nationality} is a code the importer already resolved.
     */
    @Transactional
    public void recordFromImport(UUID userId, UUID workspaceId, UUID projectId, List<ImportedBackground> rows,
                                 HttpServletRequest httpRequest) {
        List<ImportedBackground> stated = rows.stream().filter(row -> !row.statesNothing()).toList();
        if (stated.isEmpty()) {
            return;
        }
        projects.requireInWorkspace(projectId, workspaceId);
        Map<UUID, Candidate> filed = withPersonById(projectId, stated.stream()
                .map(ImportedBackground::candidateId).distinct().toList());
        for (ImportedBackground row : stated) {
            Candidate candidate = filed.get(row.candidateId());
            if (candidate == null) {
                continue;
            }
            Person person = candidate.getPerson();
            write(candidate, userId, row.localNational() != null ? row.localNational() : person.getLocalNational(),
                    row.nationality() != null ? nationalityOf(row.nationality()) : person.getNationality(),
                    row.gender() != null ? row.gender() : person.getGender(), ContactSource.CSV, httpRequest);
        }
    }

    /**
     * What a report or an integration may count, by candidate id: only values a person recorded or confirmed. An id
     * that is not this mandate's is simply absent.
     */
    @Transactional(readOnly = true)
    public Map<UUID, PersonDemographics> confirmedOf(UUID workspaceId, UUID projectId,
                                                     Collection<UUID> candidateIds) {
        if (candidateIds.isEmpty()) {
            return Map.of();
        }
        projects.requireInWorkspace(projectId, workspaceId);
        Map<UUID, PersonDemographics> confirmed = new HashMap<>();
        withPersonById(projectId, candidateIds)
                .forEach((id, candidate) -> confirmed.put(id, confirmedOf(candidate.getPerson())));
        return confirmed;
    }

    /** Read in pages: a report or an import asks for every executive of a mandate at once. */
    private Map<UUID, Candidate> withPersonById(UUID projectId, Collection<UUID> candidateIds) {
        List<UUID> ids = new ArrayList<>(candidateIds);
        Map<UUID, Candidate> found = new HashMap<>();
        for (int from = 0; from < ids.size(); from += IDS_PER_QUERY) {
            List<UUID> page = ids.subList(from, Math.min(from + IDS_PER_QUERY, ids.size()));
            candidates.findWithPersonByProjectIdAndIdIn(projectId, page).forEach(row -> found.put(row.getId(), row));
        }
        return found;
    }

    private void write(Candidate candidate, UUID userId, LocalNational localNational, String nationality,
                       Gender gender, ContactSource door, HttpServletRequest httpRequest) {
        Person person = candidate.getPerson();
        ProfileChanges changes = ProfileChanges.before(person);
        person.recordBackground(localNational, nationality, gender);
        List<Map<String, String>> changed = changes.after(person);
        if (changed.isEmpty()) {
            return;
        }
        activity.record(candidate, userId, PersonActivityKind.PROFILE_EDITED, PersonActivityDetails
                .of("door", door.name()).and(ProfileChanges.DETAIL_KEY, changed));
        stream.publish(candidate.getProjectId(), ProjectStreamKind.CANDIDATE_EDITED);
        audit.projectEvent(ProjectEventType.CANDIDATE_UPDATED, userId, person.getWorkspaceId(),
                        candidate.getProjectId(), httpRequest)
                .detail("candidateId", candidate.getId().toString())
                .detail("section", "background")
                .record();
    }

    private static String nationalityOf(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        if (!Nationalities.isCountryCode(code)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "nationality", "Choose a country from the list");
        }
        return code;
    }

    private static PersonBackgroundResponse responseOf(Person person) {
        return new PersonBackgroundResponse(
                person.getLocalNational() == null ? null : person.getLocalNational().value(),
                person.getNationality(),
                person.getGender() == null ? null : person.getGender().value(),
                person.getVersion());
    }

    /** A value still flagged as the model's is no fact, so it is never counted or sent ({@link RetiredInference}). */
    static PersonDemographics confirmedOf(Person person) {
        Set<String> inferred = person.getAiInferredFields();
        return new PersonDemographics(person.getLocalNational(),
                RetiredInference.isGuessed(inferred, RetiredInference.NATIONALITY) ? null : person.getNationality(),
                RetiredInference.isGuessed(inferred, RetiredInference.GENDER) ? null : person.getGender());
    }
}
