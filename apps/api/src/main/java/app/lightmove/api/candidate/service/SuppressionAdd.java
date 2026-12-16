package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.SuppressionReason;
import app.lightmove.api.candidate.dto.AddSuppressionRequest;
import app.lightmove.api.candidate.model.Person;
import app.lightmove.api.candidate.model.SuppressionAddition;
import app.lightmove.api.candidate.model.SuppressionKey;
import app.lightmove.api.candidate.repository.PersonRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final SuppressionEntries entries;
    private final PersonRepository people;
    private final PersonContactStop contactStop;

    @Transactional
    public SuppressionAddition add(UUID userId, UUID workspaceId, AddSuppressionRequest request,
                                   HttpServletRequest httpRequest) {
        SuppressionAddition addition = suppressions.add(userId, workspaceId, request, httpRequest);
        objectorsHolding(workspaceId, SuppressionListService.keysOf(request))
                .forEach(person -> contactStop.recordedByTeam(person, userId, httpRequest));
        return addition;
    }

    /** Who the workspace already holds under those of these keys an objection entry holds, each once. */
    private List<Person> objectorsHolding(UUID workspaceId, Collection<SuppressionKey> keys) {
        Map<UUID, Person> holders = new LinkedHashMap<>();
        entries.entriesFor(workspaceId, keys).forEach((key, entry) -> {
            if (entry.getReason() != SuppressionReason.OBJECTED) {
                return;
            }
            List<Person> found = switch (key.kind()) {
                case PROFILE_SLUG -> people.findByWorkspaceIdAndProfileSlug(workspaceId, key.normalised()).stream()
                        .toList();
                case EMAIL -> people.findByWorkspaceIdAndEmailKey(workspaceId, key.normalised());
            };
            found.forEach(person -> holders.putIfAbsent(person.getId(), person));
        });
        return List.copyOf(holders.values());
    }
}
