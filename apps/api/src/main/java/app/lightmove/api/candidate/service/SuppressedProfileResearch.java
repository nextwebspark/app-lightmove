package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.Candidate;
import app.lightmove.api.candidate.model.EnrichedProfile;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.repository.CandidateRepository;
import app.lightmove.api.core.stream.ProjectStreamKind;
import app.lightmove.api.core.stream.ProjectStreamPublisher;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Research naming a profile the suppression list holds, for someone filed under another address of it — a Sales
 * Navigator member id ({@code /in/ACoAA…}) the door's gate could not match. Nothing of the research is kept, and the
 * filing it came for is taken back: the person is erased where this filing founded them, else unmapped from it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SuppressedProfileResearch {

    private final CandidateRepository candidates;
    private final SuppressionGate suppression;
    private final CandidateRemoval removal;
    private final PersonErasureService erasure;
    private final ProjectStreamPublisher stream;

    /**
     * Takes the filing back when its research names a suppressed profile; answers whether it did. Its own transaction,
     * as {@link CandidateService#applyResearch}: the capture worker can run in the capture's after-commit callback,
     * where joining the finished transaction writes nothing.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean refuseFor(UUID projectId, UUID candidateId, EnrichedProfile research) {
        Optional<Candidate> filed = candidates.findByIdAndProjectId(candidateId, projectId);
        if (filed.isEmpty()
                || !suppression.holdsProfile(filed.get().getPerson().getWorkspaceId(), research.publicProfileUrl())) {
            return false;
        }
        takeBack(filed.get());
        return true;
    }

    /** Takes the filing back where the caller already found its research naming a suppressed profile. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void takeBack(UUID projectId, UUID candidateId) {
        candidates.findByIdAndProjectId(candidateId, projectId).ifPresent(this::takeBack);
    }

    /**
     * Never researched and on this position alone is a person the filing founded, erased; anyone the workspace held
     * before keeps what they had and loses only this mapping.
     */
    private void takeBack(Candidate candidate) {
        Person person = candidate.getPerson();
        boolean foundedByThisFiling = !person.isResearched()
                && candidates.findPositionsOfPerson(person.getWorkspaceId(), person.getId()).size() == 1;
        if (foundedByThisFiling) {
            erasure.eraseRefiledSuppressed(person.getWorkspaceId(), person.getId());
        } else {
            removal.unmap(candidate, null);
        }
        stream.publish(candidate.getProjectId(), ProjectStreamKind.CANDIDATE_EDITED);
        log.info("Candidate {} was taken back: research named a suppressed profile (person {} {})",
                candidate.getId(), person.getId(), foundedByThisFiling ? "erased" : "kept");
    }
}
