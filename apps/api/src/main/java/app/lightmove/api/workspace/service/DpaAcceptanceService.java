package app.lightmove.api.workspace.service;

import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LegalSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.workspace.model.Workspace;
import app.lightmove.api.workspace.repository.WorkspaceRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An admin accepting the data processing agreement for a workspace that has not accepted the current version (#1332,
 * B18): one founded before the agreement existed, or on an older one. A workspace that holds it records nothing.
 */
@Service
@RequiredArgsConstructor
public class DpaAcceptanceService {

    private final WorkspaceRepository workspaces;
    private final LightMoveProperties properties;
    private final AuditService audit;
    private final Clock clock;

    /** A version that is not current was read on a sheet opened before a deploy, or none is asked at all. */
    @Transactional
    public void accept(UUID userId, UUID workspaceId, String version, HttpServletRequest request) {
        LegalSettings legal = properties.legal();
        if (!legal.asksForDpa() || !legal.dpaVersion().equals(version)) {
            throw new ApiException(ErrorCode.DPA_VERSION_OUTDATED,
                    "Accepted version " + version + " is not " + legal.dpaVersion());
        }
        Workspace workspace = workspaces.lockById(workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
        if (!workspace.owesDpaAcceptance(version)) {
            return;
        }
        workspace.recordDpaAcceptance(version, userId, clock.instant());
        audit.event(WorkspaceEventType.WORKSPACE_DPA_ACCEPTED)
                .actor(userId).workspace(workspaceId).from(request)
                .detail("dpaVersion", version)
                .record();
    }
}
