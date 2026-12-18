package app.lightmove.api.assistant.dto;

import app.lightmove.api.assistant.constant.AnswerRating;
import app.lightmove.api.assistant.model.AssistantHandoff;
import app.lightmove.api.assistant.model.AssistantProposal;
import app.lightmove.api.assistant.model.AssistantQuestion;
import app.lightmove.api.assistant.model.AssistantStep;
import app.lightmove.api.assistant.model.AssistantTurn;
import app.lightmove.api.assistant.model.ChangesOutcome;
import app.lightmove.api.assistant.model.ProposalOutcome;
import app.lightmove.api.assistant.model.ProposedChange;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AssistantTurnResponse(UUID id, UUID threadId, String question, String answer,
                                    List<AssistantStep> steps, AssistantProposal proposal,
                                    List<AssistantQuestion> questions, ProposalOutcome proposalAccepted,
                                    List<ProposedChange> proposedChanges, ChangesOutcome changesApplied,
                                    List<AssistantHandoff> handoffs, AnswerRating feedback,
                                    String feedbackReason, Instant createdAt) {

    public static AssistantTurnResponse of(AssistantTurn turn) {
        return new AssistantTurnResponse(turn.getId(), turn.getThreadId(), turn.getQuestion(),
                turn.getAnswer(), turn.getSteps(), turn.getProposal(), turn.getQuestions(), turn.getProposalAccepted(),
                turn.getProposedChanges(), turn.getChangesApplied(), turn.getHandoffs(), turn.getFeedback(),
                turn.getFeedbackReason(), turn.getCreatedAt());
    }
}
