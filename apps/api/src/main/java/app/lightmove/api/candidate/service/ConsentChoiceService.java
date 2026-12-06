package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ConsentChannel;
import app.lightmove.api.candidate.constant.ConsentChoice;
import app.lightmove.api.candidate.constant.ConsentChoiceStanding;
import app.lightmove.api.candidate.constant.ConsentEventAction;
import app.lightmove.api.candidate.constant.ConsentEventVia;
import app.lightmove.api.candidate.constant.ConsentPurpose;
import app.lightmove.api.candidate.constant.ConsentStatus;
import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.constant.PersonNoteKind;
import app.lightmove.api.candidate.dto.ConsentProofNoteRequest;
import app.lightmove.api.candidate.dto.PersonRecordResponse;
import app.lightmove.api.candidate.dto.PositionConsentRowResponse;
import app.lightmove.api.candidate.dto.PositionConsentsResponse;
import app.lightmove.api.candidate.dto.RecordConsentChoiceRequest;
import app.lightmove.api.candidate.model.CandidatePrivacySettings;
import app.lightmove.api.candidate.model.ConsentChoiceAnswer;
import app.lightmove.api.candidate.model.ConsentChoiceReading;
import app.lightmove.api.candidate.model.ConsentProof;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.PersonConsent;
import app.lightmove.api.candidate.model.ShareTarget;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The four answers a colleague records for a person (V280), each proved by the person's note and consent evidence
 * files, and where those answers leave everyone on a position. A no stops all contact; none takes back a yes recorded by
 * mistake, and can never clear a no.
 */
@Service
@RequiredArgsConstructor
public class ConsentChoiceService {

    private static final String PERSON_TARGET = "person";
    private static final int MAX_EVIDENCE_FILES = 10;

    private final PersonRepository people;
    private final PersonRecordService records;
    private final PersonConsentService consentRules;
    private final PersonConsentStore consents;
    private final PersonNoteService notes;
    private final PersonContactStop contactStop;
    private final CandidatePrivacySettingsService settings;
    private final ShareTargets shareTargets;
    private final ClientViewRefresh clientView;
    private final ConsentConfirmations confirmations;
    private final PersonActivityRecorder activity;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    public PersonRecordResponse record(UUID userId, UUID workspaceId, UUID personId,
                                       RecordConsentChoiceRequest request, HttpServletRequest httpRequest) {
        CandidatePrivacySettings firm = settings.settingsOf(workspaceId);
        if (!firm.trackConsent()) {
            throw ApiException.of(ErrorCode.CONSENT_REQUESTS_OFF);
        }
        ConsentChoice choice = ApiValueEnum.require(ConsentChoice.class, request.choice(), "choice");
        Person person = people.requireInWorkspace(personId, workspaceId);
        if (choice != ConsentChoice.DECLINED && person.getDoNotContactSource() != null) {
            throw ApiException.of(ErrorCode.PERSON_OBJECTION_HELD);
        }
        Map<UUID, ShareTarget> positions = positionsOf(userId, workspaceId, choice, request.projectIds(), person);
        String body = bodyOf(request.note());
        List<UUID> documentIds = evidenceFilesOf(workspaceId, personId, request.documentIds());
        if (choice == ConsentChoice.NONE && body == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "note.body", "Say why the answer is cleared");
        }
        if (body == null && documentIds.isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "note.body",
                    "Add a note or a file that shows how they answered");
        }
        PersonNoteKind kind = kindOf(request.note());
        Instant now = clock.instant();
        Instant answeredAt = answeredAtOf(request.note(), now);
        Instant keepOnFileUntil = PersonConsentService.validUntilByHand(ConsentPurpose.KEEP_ON_FILE,
                ConsentStatus.GIVEN, answeredAt, firm, null);
        List<ConsentChoiceAnswer> answers = ConsentChoiceAnswer.of(choice, consents.consentsOf(personId),
                List.copyOf(positions.values()), keepOnFileUntil, now);
        if (answers.isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "choice", "There is no yes on file to clear");
        }

        UUID aboutProjectId = choice == ConsentChoice.THIS_ROLE && positions.size() == 1
                ? positions.keySet().iterator().next() : null;
        UUID noteId = body == null ? null
                : notes.fileConsentProof(person, aboutProjectId, kind, body, answeredAt, userId);
        ConsentChannel channel = channelOf(kind);
        ConsentProof proof = ConsentProof.ofChoice(channel, firm.noticeVersion(), noteId, documentIds);
        if (choice == ConsentChoice.DECLINED) {
            contactStop.recordedByTeam(person, userId, httpRequest);
            people.flush();
        }
        for (ConsentChoiceAnswer answer : answers) {
            UUID consentId = consents.recordByHand(workspaceId, personId, answer.purpose(), answer.projectId(),
                    answer.status(), answeredAt, answer.validUntil(), proof);
            consents.appendEvent(workspaceId, personId, consentId, ConsentEventAction.RECORDED, answer.status(),
                    ConsentEventVia.BY_HAND, null, userId, null, null, now, proof);
        }
        refreshClientViews(choice, personId, answers);

        activity.record(person, aboutProjectId, userId, PersonActivityKind.CONSENT_ANSWERED,
                PersonActivityDetails.of("choice", choice.value()).and("channel", channel.value())
                        .and("via", "by_hand").and("noteId", noteId));
        boolean emailCopy = choice.isYes() && Boolean.TRUE.equals(request.emailCopy())
                && firm.isReadyForNotices() && PrivacyEmailBudget.unreachableReasonOf(person, Set.of()) == null;
        audit.event(ProjectEventType.PERSON_CONSENT_RECORDED)
                .actor(userId).workspace(workspaceId).target(PERSON_TARGET, personId).from(httpRequest)
                .detail("choice", choice.value())
                .detail("channel", channel.value())
                .detailIfPresent("projectIds", positions.isEmpty() ? null
                        : positions.keySet().stream().map(UUID::toString).collect(Collectors.joining(",")))
                .detailIfPresent("noteId", noteId == null ? null : noteId.toString())
                .detail("documents", documentIds.size())
                .detailIfPresent("noticeVersion", proof.noticeVersion())
                .detail("copySent", Boolean.toString(emailCopy))
                .record();
        if (emailCopy) {
            confirmations.queue(workspaceId, person, linesOf(answers, positions), firm, now);
        }
        return records.toRecord(userId, person);
    }

    /** One row per candidate on the position: where their answers leave them there, and the answer that decides it. */
    @Transactional(readOnly = true)
    public PositionConsentsResponse positionConsentsOf(UUID workspaceId, UUID projectId) {
        CandidatePrivacySettings firm = settings.settingsOf(workspaceId);
        shareTargets.require(workspaceId, projectId);
        Map<UUID, UUID> candidateByPerson = consents.candidatesOnPosition(workspaceId, projectId);
        Map<UUID, List<PersonConsent>> held = consents.consentsOfEach(candidateByPerson.keySet());
        Map<UUID, Instant> objections = consents.objectionsOnPosition(workspaceId, projectId);
        Instant now = clock.instant();
        List<PositionConsentRowResponse> rows = candidateByPerson.entrySet().stream().map(entry -> {
            UUID personId = entry.getKey();
            ConsentChoiceReading reading = ConsentChoiceReading.of(objections.containsKey(personId),
                    held.getOrDefault(personId, List.of()), projectId, now);
            PersonConsent answer = reading.standing() == ConsentChoiceStanding.ASKED ? null : reading.decidedBy();
            return new PositionConsentRowResponse(entry.getValue(), personId, reading.standing().value(),
                    reading.answeredAt(objections.get(personId)),
                    answer == null || answer.answeredChannel() == null ? null : answer.answeredChannel().value(),
                    reading.endsAt(), answer == null ? null : answer.evidenceNoteId());
        }).toList();
        return new PositionConsentsResponse(firm.trackConsent(), rows);
    }

    /** The positions named, each worked by the caller with the person on it; a yes to named roles needs one. */
    private Map<UUID, ShareTarget> positionsOf(UUID userId, UUID workspaceId, ConsentChoice choice,
                                               List<UUID> projectIds, Person person) {
        Set<UUID> named = new LinkedHashSet<>();
        if (projectIds != null) {
            projectIds.stream().filter(Objects::nonNull).forEach(named::add);
        }
        if (choice == ConsentChoice.THIS_ROLE && named.isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "projectIds", "Choose at least one position");
        }
        named.forEach(projectId -> consentRules.requirePositionOf(userId, workspaceId, projectId, person));
        Map<UUID, ShareTarget> targets = shareTargets.each(named);
        if (targets.size() != named.size()) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        Map<UUID, ShareTarget> ordered = new LinkedHashMap<>();
        named.forEach(projectId -> ordered.put(projectId, targets.get(projectId)));
        return ordered;
    }

    private void refreshClientViews(ConsentChoice choice, UUID personId, List<ConsentChoiceAnswer> answers) {
        if (choice == ConsentChoice.DECLINED) {
            clientView.refreshPositionsOf(personId);
            return;
        }
        answers.stream().map(ConsentChoiceAnswer::projectId).filter(Objects::nonNull).distinct()
                .forEach(clientView::refreshPosition);
    }

    private static List<String> linesOf(List<ConsentChoiceAnswer> answers, Map<UUID, ShareTarget> positions) {
        return answers.stream().map(answer -> {
            ShareTarget position = answer.projectId() == null ? null : positions.get(answer.projectId());
            return ConsentWording.labelOf(answer.purpose(), null, position == null ? null : position.roleTitle())
                    + ": " + (answer.validUntil() == null ? "Yes"
                    : "Yes, until " + ConsentWording.dayOf(answer.validUntil()));
        }).toList();
    }

    /** Only the person's own consent evidence, at most ten: the ids are the client's to send. */
    private List<UUID> evidenceFilesOf(UUID workspaceId, UUID personId, List<UUID> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return List.of();
        }
        List<UUID> named = documentIds.stream().filter(Objects::nonNull).distinct().toList();
        if (named.size() > MAX_EVIDENCE_FILES) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "documentIds", "Attach at most 10 files");
        }
        if (!consents.consentEvidenceAmong(workspaceId, personId, named).containsAll(named)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "documentIds",
                    "Choose their consent evidence files");
        }
        return named;
    }

    /** To the minute; now when the note names no time, and never more than a few minutes ahead of the clock. */
    private static Instant answeredAtOf(ConsentProofNoteRequest note, Instant now) {
        Instant occurredAt = note == null ? null : note.occurredAt();
        if (occurredAt == null) {
            return now.truncatedTo(ChronoUnit.MINUTES);
        }
        if (occurredAt.isAfter(now.plus(PersonConsentService.ANSWER_CLOCK_SLACK))) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "note.occurredAt", "Choose a time in the past");
        }
        return occurredAt.truncatedTo(ChronoUnit.MINUTES);
    }

    private static String bodyOf(ConsentProofNoteRequest note) {
        return note == null || note.body() == null || note.body().isBlank() ? null : note.body().strip();
    }

    private static PersonNoteKind kindOf(ConsentProofNoteRequest note) {
        return note == null || note.kind() == null || note.kind().isBlank() ? PersonNoteKind.GENERAL
                : ApiValueEnum.require(PersonNoteKind.class, note.kind(), "kind of note");
    }

    private static ConsentChannel channelOf(PersonNoteKind kind) {
        return switch (kind) {
            case CALL -> ConsentChannel.PHONE;
            case MEETING -> ConsentChannel.MEETING;
            case EMAIL -> ConsentChannel.EMAIL;
            case LINKEDIN, WHATSAPP -> ConsentChannel.MESSAGE;
            case GENERAL -> ConsentChannel.IN_WRITING;
        };
    }
}
