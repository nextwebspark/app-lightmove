package app.lightmove.api.migration.service;

import app.lightmove.api.workspace.service.WorkspacePurgeContributor;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A former colleague's name is the firm's data, so it goes with the firm's workspace — at the purge, not the deletion:
 * a deleted workspace can still be restored, and its migrated notes must still name their authors when it is.
 */
@Component
@RequiredArgsConstructor
public class FormerColleagueWorkspacePurge implements WorkspacePurgeContributor {

    private final FormerColleagues colleagues;

    @Override
    public void beforePurge(UUID workspaceId) {
        colleagues.forgetAllOf(workspaceId);
    }
}
