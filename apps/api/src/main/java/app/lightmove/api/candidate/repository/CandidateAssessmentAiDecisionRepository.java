package app.lightmove.api.candidate.repository;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import app.lightmove.api.candidate.model.CandidateAssessmentAiDecision;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CandidateAssessmentAiDecisionRepository extends JpaRepository<CandidateAssessmentAiDecision, UUID> {

    /** One assessment's AI decisions log, newest first. */
    List<CandidateAssessmentAiDecision> findByScorecardIdAndWorkspaceIdOrderByDecidedAtDescIdDesc(UUID scorecardId,
                                                                                                 UUID workspaceId);

    /** Whether a person decided on an AI draft on any assessment of the position: the report's AI-assisted line. */
    @Query("""
            SELECT COUNT(decision) > 0 FROM CandidateAssessmentAiDecision decision, CandidateScorecard scorecard
            WHERE scorecard.id = decision.scorecardId AND scorecard.projectId = :projectId
              AND decision.workspaceId = :workspaceId AND decision.outcome IN :outcomes""")
    boolean existsOnProject(@Param("workspaceId") UUID workspaceId, @Param("projectId") UUID projectId,
                            @Param("outcomes") Collection<AiDraftOutcome> outcomes);
}
