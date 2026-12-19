package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.CandidateUnmapped;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.core.audit.constant.CandidateRemovalReason;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Takes someone off a mandate inside the caller's transaction; the person stays with the workspace. Deliberately not
 * transactional itself, so its package-private calls never depend on a proxy.
 */
@Component
@RequiredArgsConstructor
class CandidateRemoval {

    private final CandidateRepository candidates;
    private final PersonActivityRecorder activity;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    void unmap(Candidate candidate, UUID userId) {
        // The person stays with the workspace — their notes, contacts and history are the point of
        // keeping them — and the line saying which mandate let them go is written before the row goes.
        activity.record(candidate, userId, PersonActivityKind.UNMAPPED);
        events.publishEvent(new CandidateUnmapped(candidate.getPerson().getWorkspaceId(), candidate.getProjectId(),
                candidate.getId(), candidate.getPerson().getId(), userId));
        candidates.delete(candidate);
    }

    /** Someone mapped at a company leaving the mandate with it ({@link CompanyRemovalFollower}). */
    void unmapWithTheirCompany(Candidate candidate, UUID removedBy, UUID workspaceId) {
        unmap(candidate, removedBy);
        recordRemoved(audit.event(ProjectEventType.CANDIDATE_REMOVED).actor(removedBy).workspace(workspaceId)
                .target(AuditService.PROJECT_TARGET, candidate.getProjectId()), candidate);
    }

    /** Someone a door filed under an address whose research named a suppressed profile: no actor, the rule named. */
    void unmapRefiledSuppressed(Candidate candidate) {
        unmap(candidate, null);
        recordRemoved(audit.event(ProjectEventType.CANDIDATE_REMOVED).workspace(candidate.getPerson().getWorkspaceId())
                .target(AuditService.PROJECT_TARGET, candidate.getProjectId())
                .detail("reason", CandidateRemovalReason.SUPPRESSED_PROFILE.value()), candidate);
    }

    static void recordRemoved(AuditService.Builder event, Candidate candidate) {
        // The person's id, never their name: the trail is append-only, so a name written here would outlive their
        // erasure (#927). The person outlives the mapping, so readers resolve the name from the live row.
        event.detail("candidateId", candidate.getId().toString())
                .detail("personId", candidate.getPerson().getId().toString())
                .record();
    }
}
