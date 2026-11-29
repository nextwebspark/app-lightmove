package app.lightmove.api.migration.service;

import app.lightmove.api.workspace.model.WorkspaceDeleted;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A former colleague's name is the firm's data, so it goes with the firm's workspace. Heard inside the deletion's
 * transaction: the user rows are global, and nothing else would reach them.
 */
@Component
@RequiredArgsConstructor
class FormerColleagueWorkspaceDeletion {

    private final FormerColleagues colleagues;

    @EventListener
    void onDeleted(WorkspaceDeleted deleted) {
        colleagues.forgetAllOf(deleted.workspaceId());
    }
}
