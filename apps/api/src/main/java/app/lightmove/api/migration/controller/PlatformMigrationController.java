package app.lightmove.api.migration.controller;

import app.lightmove.api.core.security.model.AuthPrincipal;
import app.lightmove.api.core.security.rbac.PlatformAction;
import app.lightmove.api.core.security.rbac.RequirePlatformPermission;
import app.lightmove.api.core.security.rbac.RequireRecentTwoFactor;
import app.lightmove.api.migration.dto.BundleUploadResponse;
import app.lightmove.api.migration.dto.CreateMigrationRequest;
import app.lightmove.api.migration.dto.DecideMappingRequest;
import app.lightmove.api.migration.dto.MigrationFirmResponse;
import app.lightmove.api.migration.dto.MigrationMappingResponse;
import app.lightmove.api.migration.dto.PlatformMigrationResponse;
import app.lightmove.api.migration.dto.StartBundleUploadRequest;
import app.lightmove.api.migration.service.MigrationBundleUpload;
import app.lightmove.api.migration.service.MigrationMappingService;
import app.lightmove.api.migration.service.MigrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Platform → Migrations (docs/migration-console.md). Taking a firm's export holds its people's data, so starting an
 * upload asks a fresh two-factor code; its parts and finish belong to that upload, named by its id.
 */
@RestController
@RequestMapping("/api/v1/platform/migrations")
@RequiredArgsConstructor
public class PlatformMigrationController {

    private final MigrationService migrations;
    private final MigrationBundleUpload uploads;
    private final MigrationMappingService mappings;

    @GetMapping
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public List<PlatformMigrationResponse> list() {
        return migrations.list();
    }

    @GetMapping("/firms")
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public List<MigrationFirmResponse> firms() {
        return migrations.firms();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public PlatformMigrationResponse create(@AuthenticationPrincipal AuthPrincipal principal,
                                            @Valid @RequestBody CreateMigrationRequest request,
                                            HttpServletRequest httpRequest) {
        return migrations.create(principal.userId(), request, httpRequest);
    }

    @GetMapping("/{migrationId}")
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public PlatformMigrationResponse get(@PathVariable UUID migrationId) {
        return migrations.get(migrationId);
    }

    @PostMapping("/{migrationId}/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    @RequireRecentTwoFactor(PlatformAction.MIGRATION_MANAGE)
    public BundleUploadResponse startUpload(@AuthenticationPrincipal AuthPrincipal principal,
                                            @PathVariable UUID migrationId,
                                            @Valid @RequestBody StartBundleUploadRequest request) {
        return uploads.start(principal.userId(), migrationId, request.fileName(), request.sizeBytes());
    }

    @PutMapping("/{migrationId}/uploads/{uploadId}/parts/{partNumber}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public void storePart(@PathVariable UUID migrationId, @PathVariable UUID uploadId, @PathVariable int partNumber,
                          HttpServletRequest httpRequest) throws IOException {
        uploads.storePart(migrationId, uploadId, partNumber, httpRequest.getInputStream());
    }

    @PostMapping("/{migrationId}/uploads/{uploadId}/finish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public void finishUpload(@AuthenticationPrincipal AuthPrincipal principal, @PathVariable UUID migrationId,
                             @PathVariable UUID uploadId, HttpServletRequest httpRequest) {
        uploads.finish(principal.userId(), migrationId, uploadId, httpRequest);
    }

    @GetMapping("/{migrationId}/mapping")
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public MigrationMappingResponse mapping(@PathVariable UUID migrationId) {
        return mappings.view(migrationId);
    }

    @PutMapping("/{migrationId}/mapping")
    @RequirePlatformPermission(PlatformAction.MIGRATION_MANAGE)
    public MigrationMappingResponse decideMapping(@AuthenticationPrincipal AuthPrincipal principal,
                                                  @PathVariable UUID migrationId,
                                                  @Valid @RequestBody DecideMappingRequest request,
                                                  HttpServletRequest httpRequest) {
        return mappings.decide(principal.userId(), migrationId, request, httpRequest);
    }
}
