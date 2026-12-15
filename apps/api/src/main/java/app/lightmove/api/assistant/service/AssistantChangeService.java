package app.lightmove.api.assistant.service;

import app.lightmove.api.assistant.dto.ConfirmChangesRequest;
import app.lightmove.api.assistant.dto.ConfirmedChange;
import app.lightmove.api.assistant.model.AppliedChange;
import app.lightmove.api.assistant.model.AssistantThread;
import app.lightmove.api.assistant.model.AssistantTurn;
import app.lightmove.api.assistant.model.ChangesOutcome;
import app.lightmove.api.assistant.model.ProposedChange;
import app.lightmove.api.assistant.repository.AssistantThreadRepository;
import app.lightmove.api.assistant.repository.AssistantTurnRepository;
import app.lightmove.api.core.capability.CallerVia;
import app.lightmove.api.core.capability.CapabilityCaller;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import app.lightmove.api.core.security.service.ClientIpResolver;
import app.lightmove.api.publicapi.capability.CandidateCapabilities;
import app.lightmove.api.publicapi.capability.CompanyCapabilities;
import app.lightmove.api.publicapi.dto.PublicStageChange;
import app.lightmove.api.publicapi.dto.PublicStatusChange;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Makes the changes a turn proposed, once its person confirms them, and only those: each runs as that person through
 * the capability the public API and MCP use, so the gate re-checks their live access to the position for every one.
 * The turn is claimed first, in its own transaction, so a second confirmation is refused while the first runs; each
 * change commits on its own, so one refused change leaves the others made; and what became of each is written last.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AssistantChangeService {

    private final AssistantTurnRepository turns;
    private final AssistantThreadRepository threads;
    private final CandidateCapabilities candidates;
    private final CompanyCapabilities companies;
    private final ClientIpResolver clientIps;
    private final TransactionTemplate transactions;

    public ChangesOutcome confirm(UUID turnId, UUID userId, UUID workspaceId, ConfirmChangesRequest request,
                                  HttpServletRequest httpRequest) {
        Map<Integer, ConfirmedChange> asked = new LinkedHashMap<>();
        request.changes().forEach(change -> asked.putIfAbsent(change.index(), change));
        Claimed claimed = transactions.execute(status -> claim(turnId, userId, workspaceId, asked.keySet()));

        CapabilityCaller caller = new CapabilityCaller(workspaceId, userId, false, CallerVia.ASSISTANT, turnId, null,
                Set.copyOf(ApiKeyScope.dataScopes()), null, clientIps.resolve(httpRequest),
                httpRequest.getHeader("User-Agent"));
        List<AppliedChange> results = new ArrayList<>();
        try {
            asked.values().forEach(confirmed -> results.add(apply(caller, claimed.projectId(),
                    claimed.changes().get(confirmed.index()), confirmed, httpRequest)));
        } finally {
            // Whatever escaped, the turn never stays claimed: what ran is recorded, and the card shows it.
            ChangesOutcome recorded = new ChangesOutcome(List.copyOf(results), results.size() == asked.size());
            transactions.executeWithoutResult(status -> turns
                    .findForUpdateByIdAndWorkspaceIdAndActorUserId(turnId, workspaceId, userId)
                    .ifPresent(turn -> {
                        turn.recordChanges(recorded);
                        turns.save(turn);
                    }));
        }
        return new ChangesOutcome(List.copyOf(results), true);
    }

    private Claimed claim(UUID turnId, UUID userId, UUID workspaceId, Set<Integer> indexes) {
        AssistantTurn turn = turns.findForUpdateByIdAndWorkspaceIdAndActorUserId(turnId, workspaceId, userId)
                .filter(found -> !found.getProposedChanges().isEmpty())
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (turn.getChangesApplied() != null) {
            throw ApiException.of(ErrorCode.ASSISTANT_CHANGES_ALREADY_CONFIRMED);
        }
        List<ProposedChange> proposed = turn.getProposedChanges();
        if (indexes.stream().anyMatch(index -> index >= proposed.size())) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "changes",
                    "Every change must be one this answer proposed");
        }
        UUID projectId = threads.findById(turn.getThreadId()).map(AssistantThread::getProjectId)
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        turn.recordChanges(ChangesOutcome.underWay());
        turns.save(turn);
        return new Claimed(projectId, proposed);
    }

    private AppliedChange apply(CapabilityCaller caller, UUID projectId, ProposedChange change,
                                ConfirmedChange confirmed, HttpServletRequest httpRequest) {
        try {
            switch (change.capability()) {
                case CandidateCapabilities.CHANGE_STATUS -> candidates.changeStatus(caller, projectId,
                        change.targetId(), new PublicStatusChange(change.value(), confirmed.reasonId(),
                                confirmed.note()), httpRequest);
                case CandidateCapabilities.MOVE_STAGE -> candidates.moveStage(caller, projectId, change.targetId(),
                        new PublicStageChange(change.value()), httpRequest);
                case CompanyCapabilities.MOVE_STAGE -> companies.moveStage(caller, projectId, change.targetId(),
                        new PublicStageChange(change.value()), httpRequest);
                default -> throw new IllegalStateException("No capability " + change.capability()
                        + " confirms from the assistant");
            }
            return new AppliedChange(confirmed.index(), true, null);
        } catch (ApiException refused) {
            return new AppliedChange(confirmed.index(), false, refused.getCode().name());
        } catch (RuntimeException failed) {
            // A concurrent edit's lock failure or a database error refuses this change alone.
            log.error("Assistant change {} of turn {} failed", confirmed.index(), caller.credentialId(), failed);
            return new AppliedChange(confirmed.index(), false, ErrorCode.INTERNAL_ERROR.name());
        }
    }

    private record Claimed(UUID projectId, List<ProposedChange> changes) {}
}
