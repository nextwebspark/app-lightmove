package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.CandidateFiling;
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
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Research naming a profile the suppression list holds, for someone filed under another address of it — a Sales
 * Navigator member id ({@code /in/ACoAA…}) the door's gate could not match. Nothing of the research is kept, and what
 * the filing created is taken back, as the door reported it: never anything held before.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@NamedInterface(name = "api", propagate = false)
public class SuppressedProfileResearch {

    private final CandidateRepository candidates;
    private final SuppressionGate suppression;
    private final CandidateRemoval removal;
    private final PersonErasureService erasure;
    private final ProjectStreamPublisher stream;

    /**
     * Takes the filing back when its research names a suppressed profile; answers whether the research was refused. Its
     * own transaction, as {@link CandidateService#applyResearch}: the capture worker can run in the capture's
     * after-commit callback, where joining the finished transaction writes nothing.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean refuseFor(UUID projectId, UUID candidateId, CandidateFiling filing, EnrichedProfile research) {
        Optional<Candidate> filed = candidates.findByIdAndProjectId(candidateId, projectId);
        if (filed.isEmpty()
                || !suppression.holdsProfile(filed.get().getPerson().getWorkspaceId(), research.publicProfileUrl())) {
            return false;
        }
        takeBack(filed.get(), filing);
        return true;
    }

    /** Takes the filing back where the caller already found its research naming a suppressed profile. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void takeBack(UUID projectId, UUID candidateId, CandidateFiling filing) {
        candidates.findByIdAndProjectId(candidateId, projectId).ifPresent(candidate -> takeBack(candidate, filing));
    }

    /**
     * A person the filing founded is erased, unless someone has since mapped them elsewhere; a mapping it made is
     * removed; a mapping held before keeps everything and only loses the research. An unknown filing counts as held.
     */
    private void takeBack(Candidate candidate, CandidateFiling filing) {
        Person person = candidate.getPerson();
        CandidateFiling undone = filing == CandidateFiling.NEW_PERSON
                && candidates.existsByPersonIdAndProjectIdNot(person.getId(), candidate.getProjectId())
                ? CandidateFiling.NEW_MAPPING : filing;
        if (undone == CandidateFiling.NEW_PERSON) {
            erasure.eraseRefiledSuppressed(person.getWorkspaceId(), person.getId());
        } else if (undone == CandidateFiling.NEW_MAPPING) {
            removal.unmapRefiledSuppressed(candidate);
        }
        if (undone == CandidateFiling.NEW_PERSON || undone == CandidateFiling.NEW_MAPPING) {
            stream.publish(candidate.getProjectId(), ProjectStreamKind.CANDIDATE_EDITED);
        }
        log.info("Research for candidate {} named a suppressed profile (person {}): filing {} taken back as {}",
                candidate.getId(), person.getId(), filing, undone);
    }
}
