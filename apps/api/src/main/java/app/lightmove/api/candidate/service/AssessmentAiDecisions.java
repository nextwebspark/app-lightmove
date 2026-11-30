package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.AiDraftOutcome;
import app.lightmove.api.candidate.model.AiDraftDecision;
import app.lightmove.api.candidate.model.CandidateAssessmentAiDecision;
import app.lightmove.api.candidate.model.CandidateScorecard;
import app.lightmove.api.candidate.repository.CandidateAssessmentAiDecisionRepository;
import app.lightmove.api.core.llm.constant.PromptOutcome;
import app.lightmove.api.core.llm.service.PromptOutcomes;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The AI decisions log (V265): each person's decision on an AI draft, written in the transaction that adopted it, and
 * counted against the prompt version that drafted it once that commits. Staff-only, like the assessment.
 */
@Component
@RequiredArgsConstructor
class AssessmentAiDecisions {

    private static final List<String> ON_AN_AI_DRAFT = Arrays.stream(AiDraftOutcome.values())
            .filter(AiDraftOutcome::decidesAnAiDraft)
            .map(AiDraftOutcome::name)
            .toList();

    private final CandidateAssessmentAiDecisionRepository decisions;
    private final PromptOutcomes promptOutcomes;

    /** {@code scorecard} saved already: a decision row points at it. */
    void record(CandidateScorecard scorecard, List<AiDraftDecision> decided, UUID decidedBy, Instant decidedAt) {
        if (decided.isEmpty()) {
            return;
        }
        decisions.saveAll(decided.stream()
                .map(decision -> CandidateAssessmentAiDecision.of(scorecard, decision, decidedBy, decidedAt))
                .toList());
        decided.stream()
                .filter(decision -> decision.outcome().decidesAnAiDraft() && decision.origin() != null)
                .forEach(decision -> promptOutcomes.record(decision.origin().answeredBy(),
                        decision.outcome() == AiDraftOutcome.KEPT ? PromptOutcome.ACCEPTED : PromptOutcome.CHANGED));
    }

    List<CandidateAssessmentAiDecision> of(CandidateScorecard scorecard) {
        return decisions.findByScorecardIdAndWorkspaceIdOrderByDecidedAtDescIdDesc(scorecard.getId(),
                scorecard.getWorkspaceId());
    }

    boolean anyOnProject(UUID workspaceId, UUID projectId) {
        return decisions.existsOnProject(workspaceId, projectId, ON_AN_AI_DRAFT);
    }
}
