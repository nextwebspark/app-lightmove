package app.lightmove.api.migration.service;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.migration.model.FormerColleague;
import app.lightmove.api.migration.model.SourceRecordKey;
import app.lightmove.api.migration.repository.FormerColleagueRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Placeholders for the authors of migrated records who never joined (F3), one per source user per workspace. Only the
 * name is kept: the colleague's address is matched against the members in memory when users are mapped, never stored.
 */
@Service
@RequiredArgsConstructor
public class FormerColleagues {

    private final FormerColleagueRepository colleagues;
    private final UserRepository users;
    private final Clock clock;

    /** The placeholder user standing for this source user, made the first time they are met. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID placeholderFor(UUID workspaceId, SourceSystem sourceSystem, String sourceUserId, String sourceName) {
        if (sourceUserId == null || sourceUserId.isBlank() || sourceUserId.length() > SourceRecordKey.MAX_ID) {
            throw new IllegalArgumentException("A source user id is 1 to " + SourceRecordKey.MAX_ID + " characters");
        }
        return colleagues.findByWorkspaceIdAndSourceSystemAndSourceUserId(workspaceId, sourceSystem, sourceUserId)
                .map(FormerColleague::getUserId)
                .orElseGet(() -> {
                    UUID userId = users.save(User.formerColleague(sourceName == null ? "" : sourceName)).getId();
                    colleagues.save(FormerColleague.of(workspaceId, userId, sourceSystem, sourceUserId,
                            clock.instant()));
                    return userId;
                });
    }

    /**
     * A purged workspace's placeholders lose their names: the user rows are global, so its purge does not reach them,
     * and they stay so whatever still names them resolves. Safe to repeat.
     */
    @Transactional
    public void forgetAllOf(UUID workspaceId) {
        Instant now = clock.instant();
        List<UUID> userIds = colleagues.findByWorkspaceId(workspaceId).stream().map(FormerColleague::getUserId).toList();
        users.findAllById(userIds).forEach(user -> user.forgetFormerColleague(now));
    }
}
