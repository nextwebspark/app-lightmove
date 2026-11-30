package app.lightmove.api.migration.service;

import app.lightmove.api.workspace.service.SandboxWorkspaces;
import app.lightmove.api.workspace.service.WorkspacePurgeContributor;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A migration's sandbox holds the firm's people, so it goes with the firm's workspace. Workspaces are tombstoned, never
 * deleted, so no foreign key's cascade ever reaches it: when the firm's purge begins, each of its sandboxes is deleted
 * with nothing left to wait for, and the same purge pass takes it next. At the purge, not the deletion, as for
 * {@link FormerColleagueWorkspacePurge}: a firm restored in its grace period keeps its sandbox.
 */
@Component
@RequiredArgsConstructor
public class SandboxWorkspacePurge implements WorkspacePurgeContributor {

    private final SandboxWorkspaces sandboxes;
    private final Clock clock;

    @Override
    public void beforePurge(UUID workspaceId) {
        sandboxes.deleteSandboxesOf(workspaceId, clock.instant());
    }
}
