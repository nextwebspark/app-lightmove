package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.repository.PersonRepository;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin lifting an entry from the suppression list. When it was the last objection holding someone, their do not
 * contact goes with it, so a Declined is undone in one place: outreach reads do not contact, never the list.
 */
@Service
@RequiredArgsConstructor
public class SuppressionLift {

    private static final String PERSON_TARGET = "person";

    private final SuppressionListService suppressions;
    private final SuppressionGate gate;
    private final PersonRepository people;
    private final PersonActivityRecorder activity;
    private final AuditService audit;

    @Transactional
    public void remove(UUID userId, UUID workspaceId, UUID suppressionId, HttpServletRequest httpRequest) {
        List<Person> objected = people.findByWorkspaceIdAndDoNotContactSourceIsNotNull(workspaceId);
        Map<UUID, Set<UUID>> holding = gate.objectionEntriesOf(workspaceId, objected);
        List<Person> freed = objected.stream()
                .filter(person -> Set.of(suppressionId).equals(holding.get(person.getId())))
                .toList();
        suppressions.remove(userId, workspaceId, suppressionId, httpRequest);
        for (Person person : freed) {
            if (!person.clearDoNotContact()) {
                continue;
            }
            activity.record(person, null, userId, PersonActivityKind.DO_NOT_CONTACT_CLEARED,
                    PersonActivityDetails.none());
            audit.event(ProjectEventType.PERSON_DO_NOT_CONTACT_CLEARED)
                    .actor(userId).workspace(workspaceId).target(PERSON_TARGET, person.getId()).from(httpRequest)
                    .detail("liftedSuppression", suppressionId)
                    .record();
        }
    }
}
