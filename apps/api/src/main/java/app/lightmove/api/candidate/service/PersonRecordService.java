package app.lightmove.api.candidate.service;

import app.lightmove.api.project.service.ProjectAccess;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.dto.CandidateExitReasonResponse;
import app.lightmove.api.candidate.dto.ConsentStandingResponse;
import app.lightmove.api.candidate.dto.DoNotContactResponse;
import app.lightmove.api.candidate.dto.PersonConsentResponse;
import app.lightmove.api.candidate.dto.PersonPositionResponse;
import app.lightmove.api.candidate.dto.PersonPrivacyResponse;
import app.lightmove.api.candidate.dto.PersonRecordResponse;
import app.lightmove.api.candidate.dto.PersonResearchDetailsDto;
import app.lightmove.api.candidate.dto.ProcessingRestrictionResponse;
import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.ConsentChoiceReading;
import app.lightmove.api.candidate.model.ConsentStanding;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonConsent;
import app.lightmove.api.candidate.model.PersonEmployer;
import app.lightmove.api.candidate.model.PersonResearchOnFile;
import app.lightmove.api.candidate.model.StoredPhoto;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.candidate.repository.PersonPhotoRepository;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.rbac.ProjectAction;
import app.lightmove.api.core.security.rbac.WorkspaceAccess;
import app.lightmove.api.core.security.rbac.WorkspaceAction;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.project.model.Project;
import app.lightmove.api.project.service.ProjectLookup;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A workspace person as staff read them outside any one mandate, and the bridge from a mandate's row
 * to that person. Staff-only: a client seat reaches none of it.
 */
@Service
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class PersonRecordService {

    private final PersonRepository people;
    private final PersonPhotoRepository photos;
    private final CandidateRepository candidates;
    private final ProjectLookup projects;
    private final UserRepository users;
    private final ProjectAccess projectAccess;
    private final WorkspaceAccess workspaceAccess;
    private final PersonEmployerResolver employers;
    private final CandidateResponseMapper responses;
    private final CandidateExitReasons exitReasons;
    private final CandidatePrivacySettingsService privacySettings;
    private final PersonConsentStore consentStore;
    private final PersonLastTouch lastTouch;
    private final PersonVendorRecordStore vendorRecords;
    private final Clock clock;

    /** The person a mandate's row maps, after checking the mandate is the caller's workspace's. */
    @Transactional(readOnly = true)
    public UUID personOf(UUID workspaceId, UUID projectId, UUID candidateId) {
        projects.requireInWorkspace(projectId, workspaceId);
        return candidates.findPersonIdByIdAndProjectId(candidateId, projectId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    /** The person's stored photo, for the Candidates page; a stranger's id and no photo are the same 404. */
    @Transactional(readOnly = true)
    public StoredPhoto photoOf(UUID workspaceId, UUID personId) {
        return storedPhotoOf(workspaceId, personId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    /** The person's stored photo, empty for no photo and for a person of another workspace alike. */
    @Transactional(readOnly = true)
    public Optional<StoredPhoto> storedPhotoOf(UUID workspaceId, UUID personId) {
        if (!people.existsByIdAndWorkspaceId(personId, workspaceId)) {
            return Optional.empty();
        }
        return photos.findByPersonId(personId).map(photo -> new StoredPhoto(photo.getContent(), photo.getContentType()));
    }

    @Transactional(readOnly = true)
    public PersonRecordResponse recordOf(UUID userId, UUID workspaceId, UUID personId) {
        return toRecord(userId, people.requireInWorkspace(personId, workspaceId));
    }

    /** The same read for a person the caller already holds, after a change made through this service's peers. */
    PersonRecordResponse toRecord(UUID userId, Person person) {
        List<Candidate> mapped = candidates.findPositionsOfPerson(person.getWorkspaceId(), person.getId());
        Map<UUID, User> named = usersOf(Stream.concat(Stream.of(person.getCreatedBy(), person.getDoNotContactSetBy(),
                        person.getProcessingRestrictedBy(), person.getLawfulBasisSetBy()),
                mapped.stream().map(Candidate::getAddedBy)).toList());
        User filer = named.get(person.getCreatedBy());
        PersonEmployer employer = PersonEmployerResolver.employerOf(person, mapped);
        PersonResearchOnFile research = vendorRecords.researchOf(person.getWorkspaceId(), person.getId());
        return new PersonRecordResponse(person.getId(), person.getFullName(), person.getTitle(),
                employer.name(),
                employers.logosOf(person.getWorkspaceId(), Map.of(person.getId(), employer)).get(person.getId()),
                person.getSeniorityLevel() == null ? null : person.getSeniorityLevel().value(),
                person.getLinkedinUrl(), person.getProfile().enrichedAt(), person.getLocationCity(),
                person.getLocationCountry(),
                person.getLocalNational() == null ? null : person.getLocalNational().value(),
                person.getNationality(), person.getGender() == null ? null : person.getGender().value(),
                person.getYearsExperience(), person.getSummary(),
                CandidateResponseMapper.compensationOf(person), CandidateResponseMapper.careerOf(person),
                responses.contactsOf(person),
                positionsOf(userId, person.getWorkspaceId(), mapped, null, named),
                person.getOwnerUserId(), doNotContactOf(person, named),
                processingRestrictionOf(userId, person, named), privacyOf(person, named),
                List.copyOf(person.getTagIds()),
                person.getSource().value(), person.getCreatedAt(), person.getCreatedBy(),
                filer == null ? null : filer.getFullName(), PersonResearchDetailsDto.of(research.details()),
                research.vendorSeenAt());
    }

    /**
     * Every mandate mapping the person. Opened from a position, that one leads and the rest follow
     * oldest first; opened from the workspace's Candidates page, the newest leads. A position the caller is not on
     * is listed without its title.
     */
    @Transactional(readOnly = true)
    public List<PersonPositionResponse> positionsOf(UUID userId, UUID workspaceId, UUID personId,
                                                    UUID currentProjectId) {
        people.requireInWorkspace(personId, workspaceId);
        List<Candidate> mapped = candidates.findPositionsOfPerson(workspaceId, personId);
        return positionsOf(userId, workspaceId, mapped, currentProjectId,
                usersOf(mapped.stream().map(Candidate::getAddedBy).toList()));
    }

    private List<PersonPositionResponse> positionsOf(UUID userId, UUID workspaceId, List<Candidate> mapped,
                                                     UUID currentProjectId, Map<UUID, User> named) {
        List<UUID> projectIds = mapped.stream().map(Candidate::getProjectId).distinct().toList();
        Map<UUID, Project> mandates = projects.findAllById(projectIds)
                .stream().collect(Collectors.toMap(Project::getId, Function.identity()));
        Set<UUID> workable = projectAccess.projectsWithAction(userId, workspaceId, projectIds,
                ProjectAction.WORK_EXECUTE);
        Map<UUID, CandidateExitReasonResponse> why = exitReasons.givenTo(workspaceId, mapped).stream()
                .collect(Collectors.toMap(CandidateExitReasonResponse::candidateId, Function.identity()));
        Comparator<Candidate> order = currentProjectId == null
                ? Comparator.comparing(Candidate::getCreatedAt).reversed()
                : Comparator.comparing((Candidate row) -> !row.getProjectId().equals(currentProjectId));
        return mapped.stream()
                .sorted(order)
                .map(row -> {
                    Project mandate = mandates.get(row.getProjectId());
                    User filer = named.get(row.getAddedBy());
                    boolean workableHere = workable.contains(row.getProjectId());
                    return new PersonPositionResponse(row.getId(), row.getProjectId(),
                            mandate == null || !workableHere ? null : mandate.getPositionTitle(), row.getStatus().getStatusKey(),
                            row.getAddedBy(), filer == null ? null : filer.getFullName(), row.getCreatedAt(),
                            row.getSource().value(), workableHere,
                            row.getStatus().getLabel(), row.getStatus().getColour().value(),
                            CandidateResponseMapper.stageOf(row.getStatus()), row.getStatusChangedAt(),
                            mandate != null && mandate.isArchived(), why.get(row.getId()));
                })
                .toList();
    }

    static DoNotContactResponse doNotContactOf(Person person, Map<UUID, User> named) {
        if (!person.isDoNotContact()) {
            return null;
        }
        User setter = person.getDoNotContactSetBy() == null ? null : named.get(person.getDoNotContactSetBy());
        return new DoNotContactResponse(person.getDoNotContactReason(), person.getDoNotContactSetBy(),
                setter == null ? null : setter.getFullName(), person.getDoNotContactSetAt());
    }

    /** {@code mayLift}: whoever restricted them, or a {@code WORKSPACE_MANAGE} holder, as the write checks. */
    private ProcessingRestrictionResponse processingRestrictionOf(UUID userId, Person person,
                                                                  Map<UUID, User> named) {
        if (!person.isProcessingRestricted()) {
            return null;
        }
        boolean mayLift = userId.equals(person.getProcessingRestrictedBy())
                || workspaceAccess.holdsAction(userId, person.getWorkspaceId(), WorkspaceAction.WORKSPACE_MANAGE);
        User restrictor = person.getProcessingRestrictedBy() == null ? null
                : named.get(person.getProcessingRestrictedBy());
        return new ProcessingRestrictionResponse(person.getProcessingRestrictedReason(),
                person.getProcessingRestrictedBy(), restrictor == null ? null : restrictor.getFullName(),
                person.getProcessingRestrictedAt(), mayLift);
    }

    private PersonPrivacyResponse privacyOf(Person person, Map<UUID, User> named) {
        CandidatePrivacySettings firm = privacySettings.settingsOf(person.getWorkspaceId());
        User setter = person.getLawfulBasisSetBy() == null ? null : named.get(person.getLawfulBasisSetBy());
        Instant now = clock.instant();
        List<PersonConsent> held = consentStore.consentsOf(person.getId());
        Map<UUID, User> askers = usersOf(held.stream().map(PersonConsent::requestedBy).toList());
        LawfulBasis basis = PersonPrivacyService.basisOf(person, firm);
        // A consent to keep them on file, or for a position they are on, holds them (#1474); sharing alone does not.
        boolean consentInForce = held.stream().anyMatch(consent -> consent.isLiveAt(now)
                && (consent.purpose() == ConsentPurpose.KEEP_ON_FILE || consent.purpose() == ConsentPurpose.MANDATE));
        // Only a workspace that asks for consent draws the standing, so only it pays for the last-touch read.
        boolean objected = person.getDoNotContactSource() != null;
        ConsentStanding standing = firm.trackConsent()
                ? ConsentStanding.of(objected, held, lastTouch.of(person.getId()), now) : null;
        ConsentChoiceReading choice = standing == null ? null : ConsentChoiceReading.of(objected, held, null, now);
        return new PersonPrivacyResponse(basis.value(),
                person.getLawfulBasis() == null, setter == null ? null : setter.getFullName(),
                person.getLawfulBasisSetAt(), person.getPrivacyNotifiedAt(),
                person.getPrivacyNoticeChannel() == null ? null : person.getPrivacyNoticeChannel().value(),
                person.getPrivacyNoticeVersion(), firm.noticeVersion(), person.optedOutByEmailAt(),
                held.stream().map(consent -> consentOf(consent, askers, now)).toList(),
                basis == LawfulBasis.CONSENT && !consentInForce,
                standing == null ? null
                        : new ConsentStandingResponse(standing.tone().value(), standing.reviewFrom(),
                                standing.heldWhileOpen(), choice.standing().value(),
                                ConsentChoiceReading.positionsForThisRole(held, now)));
    }

    private static PersonConsentResponse consentOf(PersonConsent consent, Map<UUID, User> askers, Instant now) {
        User asker = consent.requestedBy() == null ? null : askers.get(consent.requestedBy());
        return new PersonConsentResponse(consent.id(), consent.purpose().value(), consent.projectId(),
                consent.status().value(), consent.requestedAt(), asker == null ? null : asker.getFullName(),
                consent.isOpenAt(now) ? consent.requestExpiresAt() : null, consent.answeredAt(),
                consent.answeredVia() == null ? null : consent.answeredVia().value(), consent.validUntil(),
                consent.clientNamedAt(now),
                consent.answeredChannel() == null ? null : consent.answeredChannel().value(),
                consent.evidenceDocumentId(), consent.evidenceText(), consent.noticeVersion(),
                consent.evidenceNoteId(), consent.evidenceDocumentIds());
    }

    private Map<UUID, User> usersOf(Collection<UUID> ids) {
        return users.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }
}
