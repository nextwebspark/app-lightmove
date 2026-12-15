package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.dto.AddSuppressionRequest;
import app.lightmove.api.candidate.model.SuppressionAddition;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin adding to the suppression list, the counterpart of {@link SuppressionLift}. An objection also reaches the
 * people the workspace already holds under its keys: outreach reads do not contact, never the list, so each is marked
 * as the team's record of their objection.
 */
@Service
@RequiredArgsConstructor
public class SuppressionAdd {

    private final SuppressionListService suppressions;
    private final PersonContactStop contactStop;

    @Transactional
    public SuppressionAddition add(UUID userId, UUID workspaceId, AddSuppressionRequest request,
                                   HttpServletRequest httpRequest) {
        SuppressionAddition addition = suppressions.add(userId, workspaceId, request, httpRequest);
        addition.objectorsOnFile().forEach(person -> contactStop.recordedByTeam(person, userId, httpRequest));
        return addition;
    }
}
