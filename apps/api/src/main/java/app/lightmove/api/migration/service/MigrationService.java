package app.lightmove.api.migration.service;

import app.lightmove.api.core.audit.constant.PlatformEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.security.model.User;
import app.lightmove.api.core.security.repository.UserRepository;
import app.lightmove.api.migration.dto.CreateMigrationRequest;
import app.lightmove.api.migration.dto.MigrationFirmResponse;
import app.lightmove.api.migration.dto.PlatformMigrationResponse;
import app.lightmove.api.migration.model.Migration;
import app.lightmove.api.migration.model.MigrationDraft;
import app.lightmove.api.migration.repository.MigrationRepository;
import app.lightmove.api.workspace.service.SandboxWorkspaces;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Platform → Migrations (docs/migration-console.md): a migration for a firm, with its own service account and a
 * sandbox founded beside the firm's workspace. Nobody from Uncava joins either; the operator's id is on the platform
 * audit trail and never on a tenant row.
 */
@Service
@RequiredArgsConstructor
public class MigrationService {

    static final int FIRM_SUGGESTIONS = 200;

    private final MigrationRepository migrations;
    private final UserRepository users;
    private final SandboxWorkspaces sandboxes;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<MigrationFirmResponse> firmsNamed(String text) {
        return sandboxes.eligibleFirmsNamed(text, FIRM_SUGGESTIONS).stream()
                .map(firm -> new MigrationFirmResponse(firm.getId(), firm.getName(), firm.getSlug()))
                .toList();
    }

    @Transactional
    public PlatformMigrationResponse create(UUID operatorId, CreateMigrationRequest request,
                                            HttpServletRequest httpRequest) {
        sandboxes.requireEligibleFirm(request.firmWorkspaceId());
        int refNumber = migrations.nextRefNumber();
        User serviceAccount = users.saveAndFlush(User.serviceAccountForMigration(Migration.refOf(refNumber)));
        UUID sandboxId = sandboxes.foundFor(request.firmWorkspaceId(), serviceAccount.getId());
        UUID migrationId = migrations.insert(new MigrationDraft(request.firmWorkspaceId(), request.source(),
                request.label().strip(), operatorId), refNumber, serviceAccount.getId(), sandboxId);
        audit.event(PlatformEventType.MIGRATION_CREATED)
                .actor(operatorId)
                .target("migration", migrationId)
                .detail("ref", Migration.refOf(refNumber))
                .detail("firmWorkspaceId", request.firmWorkspaceId().toString())
                .detail("sandboxWorkspaceId", sandboxId.toString())
                .detail("source", request.source().name())
                .from(httpRequest)
                .record();
        return PlatformMigrationResponse.of(require(migrationId));
    }

    @Transactional(readOnly = true)
    public List<PlatformMigrationResponse> list() {
        return migrations.newestFirst().stream().map(PlatformMigrationResponse::summaryOf).toList();
    }

    @Transactional(readOnly = true)
    public PlatformMigrationResponse get(UUID migrationId) {
        return PlatformMigrationResponse.of(require(migrationId));
    }

    Migration require(UUID migrationId) {
        return migrations.find(migrationId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }
}
