package app.lightmove.api.candidate.repository;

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
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM app_lm_candidate_assessment_ai_decision decision
                           JOIN app_lm_candidate_scorecard scorecard ON scorecard.id = decision.scorecard_id
                           WHERE decision.workspace_id = :workspaceId AND scorecard.project_id = :projectId
                             AND decision.outcome IN (:outcomes))""", nativeQuery = true)
    boolean existsOnProject(@Param("workspaceId") UUID workspaceId, @Param("projectId") UUID projectId,
                            @Param("outcomes") Collection<String> outcomes);
}
