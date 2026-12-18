package app.lightmove.api.assistant.service;

import app.lightmove.api.assistant.constant.AnswerRating;
import app.lightmove.api.assistant.dto.AssistantThreadResponse;
import app.lightmove.api.assistant.dto.AssistantThreadSummary;
import app.lightmove.api.assistant.dto.AssistantTurnResponse;
import app.lightmove.api.assistant.model.AssistantProposal;
import app.lightmove.api.assistant.model.AssistantStepEvent;
import app.lightmove.api.assistant.model.AssistantThread;
import app.lightmove.api.assistant.model.AssistantTurn;
import app.lightmove.api.assistant.repository.AssistantThreadRepository;
import app.lightmove.api.assistant.repository.AssistantTurnRepository;
import app.lightmove.api.assistant.tool.AssistantToolContext;
import app.lightmove.api.assistant.tool.TurnRecorder;
import app.lightmove.api.billing.usage.constant.UsageKind;
import app.lightmove.api.billing.usage.model.MeteredUse;
import app.lightmove.api.billing.usage.service.UsageRecorder;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.AssistantSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.rbac.ProjectAccess;
import app.lightmove.api.core.security.rbac.ProjectAction;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Answers a question in one request through {@link AssistantAgent}, and saves the answer as a turn of
 * the chat. Nothing is written when the model call fails before finding anything. A chat is read back,
 * and its answers rated, only by its own person while they may still work its position.
 */
@Slf4j
@Service
public class AssistantService {

    private static final int MAX_THREADS = 50;
    private static final int MAX_TITLE = 80;

    private final AssistantThreadRepository threads;
    private final AssistantTurnRepository turns;
    private final AssistantAgent agent;
    private final TransactionTemplate transactions;
    private final AuditService audit;
    private final UsageRecorder usage;
    private final ProjectAccess projectAccess;
    private final AssistantMeters meters;
    private final AssistantSettings settings;

    public AssistantService(AssistantThreadRepository threads, AssistantTurnRepository turns,
                            AssistantAgent agent, TransactionTemplate transactions, AuditService audit,
                            UsageRecorder usage, ProjectAccess projectAccess, AssistantMeters meters,
                            LightMoveProperties properties) {
        this.threads = threads;
        this.turns = turns;
        this.agent = agent;
        this.transactions = transactions;
        this.audit = audit;
        this.usage = usage;
        this.projectAccess = projectAccess;
        this.meters = meters;
        this.settings = properties.assistant();
    }

    public List<AssistantThreadSummary> threads(UUID userId, UUID workspaceId, UUID projectId) {
        return threads.findByWorkspaceIdAndUserIdAndProjectIdOrderByUpdatedAtDesc(
                        workspaceId, userId, projectId, PageRequest.of(0, MAX_THREADS))
                .stream().map(AssistantThreadSummary::of).toList();
    }

    public AssistantThreadResponse thread(UUID threadId, UUID userId, UUID workspaceId) {
        AssistantThread thread = requireReadable(threads.findByIdAndWorkspaceIdAndUserId(threadId, workspaceId, userId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND)), userId, workspaceId);
        List<AssistantTurnResponse> answered = turns.findByThreadIdOrderByCreatedAtAsc(thread.getId())
                .stream().map(AssistantTurnResponse::of).toList();
        return new AssistantThreadResponse(thread.getId(), thread.getTitle(), thread.getProjectId(),
                answered);
    }

    /** The person's thumb on one of their own answers, with what they wrote beside it; a second replaces the first. */
    @Transactional
    public AssistantTurnResponse rate(UUID turnId, UUID userId, UUID workspaceId, AnswerRating rating,
                                      String reason) {
        AssistantTurn turn = turns.findForUpdateByIdAndWorkspaceIdAndActorUserId(turnId, workspaceId, userId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        requireReadable(threads.findById(turn.getThreadId())
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND)), userId, workspaceId);
        String written = reason == null || reason.isBlank() ? null : reason.strip();
        turn.rate(rating, written, Instant.now());
        return AssistantTurnResponse.of(turns.saveAndFlush(turn));
    }

    /**
     * A chat is the research of one position, so it is read as asking is allowed: with {@code WORK_EXECUTE} on that
     * position now. One whose position was deleted, or that its person may no longer work, answers as one that is not
     * theirs, so the panel stops looking for an answer it will never be shown.
     */
    private AssistantThread requireReadable(AssistantThread thread, UUID userId, UUID workspaceId) {
        if (thread.getProjectId() == null
                || !projectAccess.allows(userId, workspaceId, thread.getProjectId(), ProjectAction.WORK_EXECUTE)) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        return thread;
    }

    /**
     * Null for a new chat. Called before the answer starts streaming, so someone else's chat, or one
     * from another project, is a plain 404.
     */
    public AssistantThread requireThread(UUID userId, UUID workspaceId, UUID projectId, UUID threadId) {
        if (threadId == null) {
            return null;
        }
        return threads.findByIdAndWorkspaceIdAndUserId(threadId, workspaceId, userId)
                .filter(thread -> projectId.equals(thread.getProjectId()))
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    /**
     * The chat a first question starts, saved before it is answered so the stream can name it and the
     * panel can look an answer that outlives its stream up by id.
     */
    public AssistantThread foundThread(UUID userId, UUID workspaceId, UUID projectId, String question) {
        return threads.save(AssistantThread.of(workspaceId, userId, projectId, titleOf(question)));
    }

    /** Takes back a chat whose first question was never answered. */
    public void discardIfUnanswered(AssistantThread founded) {
        transactions.executeWithoutResult(status -> {
            if (turns.findByThreadIdOrderByCreatedAtAsc(founded.getId()).isEmpty()) {
                threads.deleteById(founded.getId());
            }
        });
    }

    /** The project was authorised by the controller and {@code existing} by {@link #requireThread}. */
    public AssistantTurnResponse ask(UUID userId, UUID workspaceId, UUID projectId,
                                     AssistantThread existing, String question,
                                     Consumer<AssistantStepEvent> onStep,
                                     Consumer<AssistantProposal> onProposal) {
        long startedAt = System.nanoTime();
        List<AssistantTurn> history = recentOf(existing == null ? List.of()
                : turns.findByThreadIdOrderByCreatedAtAsc(existing.getId()));

        TurnRecorder recorder = new TurnRecorder(onStep, onProposal);
        AssistantToolContext context = new AssistantToolContext(userId, workspaceId, projectId, recorder);
        String answer;
        try {
            answer = agent.answer(question, history, context);
        } catch (RuntimeException failed) {
            meters.record(recorder, millisSince(startedAt));
            throw failed;
        }

        AssistantTurnResponse saved = transactions.execute(status -> {
            AssistantThread thread = existing != null ? existing
                    : threads.save(AssistantThread.of(workspaceId, userId, projectId,
                            titleOf(question)));
            AssistantTurn answered = AssistantTurn.answered(thread, question, answer,
                    recorder.steps(), recorder.askedQuestions() ? null : recorder.proposal(),
                    recorder.questions(), recorder.askedQuestions() ? List.of() : recorder.proposedChanges(),
                    recorder.askedQuestions() ? List.of() : recorder.handoffs(), recorder.spend());
            answered.measured(recorder.roundTimings(), recorder.contextTokens());
            AssistantTurn turn = turns.saveAndFlush(answered);
            threads.touch(thread.getId(), Instant.now());
            return AssistantTurnResponse.of(turn);
        });
        long answerMs = millisSince(startedAt);
        log.info("Assistant answered in {}ms with {} tool steps", answerMs, recorder.steps().size());
        audit.event(ProjectEventType.ASSISTANT_ASKED)
                .actor(userId).workspace(workspaceId).target(AuditService.PROJECT_TARGET, projectId)
                .detail("threadId", saved.threadId().toString())
                .detail("turnId", saved.id().toString())
                .detail("vendorSearches", String.valueOf(recorder.vendorSearches()))
                .detail("answerMs", String.valueOf(answerMs))
                .detail("toolSteps", String.valueOf(recorder.steps().size()))
                .detail("rounds", String.valueOf(recorder.roundTimings().rounds()))
                .detail("modelMs", String.valueOf(recorder.roundTimings().modelMs()))
                .detail("slowestRoundMs", String.valueOf(recorder.roundTimings().slowestRoundMs()))
                .detail("roundsReAsked", String.valueOf(recorder.roundTimings().reAsked()))
                .detail("toolStepMsTotal", String.valueOf(recorder.toolStepMsTotal()))
                .detail("skills", String.join(",", recorder.skillsUsed()))
                .detail("questionsAsked", String.valueOf(recorder.questions().size()))
                .detail("companiesOnCard", String.valueOf(
                        recorder.proposal() == null ? 0 : recorder.proposal().companies().size()))
                .detail("outcome", recorder.outcome().name())
                .record();
        usage.record(MeteredUse.of(workspaceId, userId, projectId, UsageKind.ASSISTANT_ASK, 1));
        meters.record(recorder, answerMs);
        return saved;
    }

    private static long millisSince(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    private List<AssistantTurn> recentOf(List<AssistantTurn> history) {
        return history.subList(Math.max(0, history.size() - settings.historyWindow()), history.size());
    }

    private static String titleOf(String question) {
        String flattened = question.replaceAll("\\s+", " ").strip();
        return flattened.length() <= MAX_TITLE ? flattened : flattened.substring(0, MAX_TITLE).strip();
    }
}
