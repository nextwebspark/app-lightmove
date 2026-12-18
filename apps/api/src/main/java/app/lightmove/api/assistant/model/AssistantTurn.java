package app.lightmove.api.assistant.model;

import app.lightmove.api.assistant.constant.AnswerRating;
import app.lightmove.api.core.persistence.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One answered question in a chat: the steps taken, the company card proposed and what was filed from it,
 * or the clarifying questions asked in its place.
 */
@Entity
@Table(name = "app_lm_assistant_turn")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssistantTurn extends BaseEntity {

    @Column(name = "thread_id", nullable = false, updatable = false)
    private UUID threadId;

    @Column(name = "actor_user_id", nullable = false, updatable = false)
    private UUID actorUserId;

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @Column(name = "question", nullable = false, updatable = false)
    private String question;

    @Column(name = "answer", nullable = false, updatable = false)
    private String answer;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposal", updatable = false)
    private AssistantProposal proposal;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "steps", nullable = false, updatable = false)
    private List<AssistantStep> steps = List.of();

    @Column(name = "model", updatable = false, length = 64)
    private String model;

    @Column(name = "input_tokens", updatable = false)
    private Integer inputTokens;

    @Column(name = "output_tokens", updatable = false)
    private Integer outputTokens;

    @Column(name = "rounds", updatable = false)
    private Integer rounds;

    @Column(name = "context_tokens", updatable = false)
    private Integer contextTokens;

    @Column(name = "peak_context_tokens", updatable = false)
    private Integer peakContextTokens;

    @Column(name = "cached_tokens", updatable = false)
    private Integer cachedTokens;

    @Enumerated(EnumType.STRING)
    @Column(name = "feedback", length = 16)
    private AnswerRating feedback;

    @Column(name = "feedback_reason", length = 500)
    private String feedbackReason;

    @Column(name = "feedback_at")
    private Instant feedbackAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "questions", updatable = false)
    private List<AssistantQuestion> questions;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposal_accepted")
    private ProposalOutcome proposalAccepted;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposed_changes", updatable = false)
    private List<ProposedChange> proposedChanges;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "changes_applied")
    private ChangesOutcome changesApplied;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "handoffs", updatable = false)
    private List<AssistantHandoff> handoffs;

    public static AssistantTurn answered(AssistantThread thread, String question, String answer,
                                         List<AssistantStep> steps, AssistantProposal proposal,
                                         List<AssistantQuestion> questions, List<ProposedChange> proposedChanges,
                                         List<AssistantHandoff> handoffs, ModelSpend spend) {
        AssistantTurn turn = new AssistantTurn();
        turn.threadId = thread.getId();
        turn.actorUserId = thread.getUserId();
        turn.workspaceId = thread.getWorkspaceId();
        turn.question = question;
        turn.answer = answer;
        turn.steps = List.copyOf(steps);
        turn.proposal = proposal;
        turn.questions = questions.isEmpty() ? null : List.copyOf(questions);
        turn.proposedChanges = proposedChanges.isEmpty() ? null : List.copyOf(proposedChanges);
        turn.handoffs = handoffs.isEmpty() ? null : List.copyOf(handoffs);
        turn.model = spend.model();
        turn.inputTokens = spend.inputTokens();
        turn.outputTokens = spend.outputTokens();
        return turn;
    }

    /** What the answer's rounds took, kept to size the next phases on; set before the turn is first saved. */
    public void measured(RoundTimings timings, ContextTokens context) {
        this.rounds = timings.rounds();
        this.contextTokens = context.first();
        this.peakContextTokens = context.peak();
        this.cachedTokens = context.cached();
    }

    /** A second rating replaces the first: the person changed their mind. */
    public void rate(AnswerRating rating, String reason, Instant at) {
        this.feedback = rating;
        this.feedbackReason = reason;
        this.feedbackAt = at;
    }

    public List<AssistantQuestion> getQuestions() {
        return questions == null ? List.of() : questions;
    }

    public void recordAccepted(ProposalOutcome outcome) {
        this.proposalAccepted = outcome;
    }

    public List<ProposedChange> getProposedChanges() {
        return proposedChanges == null ? List.of() : proposedChanges;
    }

    public List<AssistantHandoff> getHandoffs() {
        return handoffs == null ? List.of() : handoffs;
    }

    public void recordChanges(ChangesOutcome outcome) {
        this.changesApplied = outcome;
    }
}
