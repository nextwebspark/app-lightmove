package app.lightmove.api.workspace.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.workspace.constant.WorkspaceStatus;
import app.lightmove.api.workspace.model.Workspace;
import app.lightmove.api.workspace.repository.WorkspaceRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Workspace's door for a migration's sandbox (docs/migration-console.md). Founded by the migration's own account, not a
 * person: no membership, no trial and no subscription, so it spends nothing and is refused nothing a review needs.
 * The firm's reviewers are invited into it later; nobody from Uncava ever joins it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SandboxWorkspaces {

    private final WorkspaceRepository workspaces;

    /** @throws ApiException {@code MIGRATION_FIRM_NOT_ELIGIBLE} unless the firm is a live, undeleted workspace */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID foundFor(UUID firmWorkspaceId, UUID foundedBy) {
        Workspace firm = requireEligibleFirm(firmWorkspaceId);
        String slug = SlugGenerator.from(firm.getName() + " sandbox", workspaces::existsBySlug);
        Workspace sandbox = workspaces.saveAndFlush(Workspace.sandboxOf(firm, slug, foundedBy));
        log.info("Sandbox workspace {} founded for workspace {}", sandbox.getId(), firmWorkspaceId);
        return sandbox.getId();
    }

    /** Every one, never the first page of them: the console's picker searches them as they are typed. */
    @Transactional(readOnly = true)
    public List<Workspace> eligibleFirms() {
        return workspaces.findEligibleFirms();
    }

    /** A firm a migration may load into: live, not deleted, and not itself a sandbox. */
    @Transactional(readOnly = true)
    public Workspace requireEligibleFirm(UUID firmWorkspaceId) {
        return workspaces.findById(firmWorkspaceId)
                .filter(firm -> firm.getStatus() == WorkspaceStatus.ACTIVE && firm.getDeletedAt() == null)
                .filter(firm -> !firm.isSandbox())
                .orElseThrow(() -> ApiException.of(ErrorCode.MIGRATION_FIRM_NOT_ELIGIBLE));
    }
}
