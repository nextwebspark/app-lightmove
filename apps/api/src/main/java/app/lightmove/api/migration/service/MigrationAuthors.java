package app.lightmove.api.migration.service;

import app.lightmove.api.core.migration.service.ImportedAuthors;
import app.lightmove.api.migration.repository.FormerColleagueRepository;
import app.lightmove.api.core.security.membership.WorkspaceMemberRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** A migrated record's author holds a membership row in the workspace, live or ended, or is one of its placeholders. */
@Component
@RequiredArgsConstructor
class MigrationAuthors implements ImportedAuthors {

    private final WorkspaceMemberRepository members;
    private final FormerColleagueRepository colleagues;

    @Override
    public void requireAuthorIn(UUID workspaceId, UUID authorId) {
        if (members.findByWorkspaceIdAndUserId(workspaceId, authorId).isEmpty()
                && !colleagues.existsByWorkspaceIdAndUserId(workspaceId, authorId)) {
            throw new IllegalArgumentException("A migrated record's author is neither a member nor a former colleague"
                    + " of its workspace");
        }
    }
}
