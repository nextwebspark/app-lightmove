package app.lightmove.api.migration.service;

import app.lightmove.api.core.audit.constant.PlatformEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.MigrationSettings;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.migration.constant.BundleState;
import app.lightmove.api.migration.dto.BundleUploadResponse;
import app.lightmove.api.migration.model.BundleParts;
import app.lightmove.api.migration.model.HeldBundle;
import app.lightmove.api.migration.model.Migration;
import app.lightmove.api.migration.model.MigrationCheckQueued;
import app.lightmove.api.migration.model.StoredPart;
import app.lightmove.api.migration.repository.MigrationPartRepository;
import app.lightmove.api.migration.repository.MigrationRepository;
import app.lightmove.api.migration.repository.StagedRecordRepository;
import app.lightmove.api.workspace.service.SandboxWorkspaces;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A firm's export arriving in the console, in parts of {@link MigrationSettings#PART_SIZE_BYTES} so no request carries
 * more than Cloud Run takes. Each PUT is stored under a key of its own and recorded under the migration's row lock, so
 * once the finish has run, the bytes the check reads can never change.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MigrationBundleUpload {

    static final String BUNDLE_CONTENT_TYPE = "application/octet-stream";

    private final MigrationRepository migrations;
    private final MigrationPartRepository parts;
    private final StagedRecordRepository staged;
    private final MigrationService service;
    private final SandboxWorkspaces firms;
    private final DocumentStore store;
    private final TransactionTemplate transactions;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final LightMoveProperties properties;

    /**
     * Throws away the last upload, its parts and whatever it staged, and opens a new one.
     *
     * @throws ApiException {@code MIGRATION_CHECK_RUNNING}, {@code MIGRATION_BUNDLE_TOO_LARGE},
     *                      {@code MIGRATION_FIRM_NOT_ELIGIBLE}
     */
    public BundleUploadResponse start(UUID operatorId, UUID migrationId, String fileName, long sizeBytes) {
        if (sizeBytes > properties.migration().maxBundleSize().toBytes()) {
            throw ApiException.of(ErrorCode.MIGRATION_BUNDLE_TOO_LARGE);
        }
        Migration migration = service.require(migrationId);
        firms.requireEligibleFirm(migration.firmWorkspaceId());
        UUID uploadId = UUID.randomUUID();
        HeldBundle replaced = transactions.execute(status -> {
            HeldBundle held = lock(migrationId);
            if (held.state().isBeingChecked()) {
                throw ApiException.of(ErrorCode.MIGRATION_CHECK_RUNNING);
            }
            parts.deleteAll(migrationId);
            migrations.startUpload(migrationId, uploadId, fileName.strip(), sizeBytes, operatorId);
            return held;
        });
        // Only the upload this one replaced: another start racing this one deletes its own predecessor, never ours.
        if (replaced != null && replaced.uploadId() != null) {
            deleteStored(migration, migration.uploadPrefix(replaced.uploadId()));
        }
        WorkspaceScope.run(migration.firmWorkspaceId(), () -> transactions.executeWithoutResult(status ->
                staged.deleteAll(migration.firmWorkspaceId(), migrationId)));
        return new BundleUploadResponse(uploadId, MigrationSettings.PART_SIZE_BYTES,
                new BundleParts(sizeBytes).count());
    }

    /**
     * Stores one part, which must be the size its number calls for. A part sent again replaces the one before it.
     *
     * @throws ApiException {@code MIGRATION_UPLOAD_NOT_OPEN}, {@code MIGRATION_PART_INVALID},
     *                      {@code MIGRATION_FIRM_NOT_ELIGIBLE}
     */
    public void storePart(UUID migrationId, UUID uploadId, int partNumber, InputStream body) {
        Migration migration = service.require(migrationId);
        if (!isUploading(migration, uploadId)) {
            throw ApiException.of(ErrorCode.MIGRATION_UPLOAD_NOT_OPEN);
        }
        firms.requireEligibleFirm(migration.firmWorkspaceId());
        int expected = new BundleParts(migration.bundleSizeBytes()).expectedSize(partNumber);
        byte[] bytes;
        try {
            bytes = body.readNBytes(MigrationSettings.PART_SIZE_BYTES + 1);
        } catch (IOException unread) {
            throw new UncheckedIOException("A migration part could not be read", unread);
        }
        if (expected <= 0 || bytes.length != expected) {
            throw ApiException.of(ErrorCode.MIGRATION_PART_INVALID);
        }
        String key = migration.partKey(uploadId, partNumber) + "-" + UUID.randomUUID();
        try {
            store.put(key, new ByteArrayInputStream(bytes), bytes.length, BUNDLE_CONTENT_TYPE);
        } catch (IOException unstored) {
            throw new UncheckedIOException("A migration part could not be stored", unstored);
        }
        StoredPart part = new StoredPart(partNumber, bytes.length, key);
        List<String> replaced = transactions.execute(status -> lock(migrationId).isUploading(uploadId)
                ? parts.record(migrationId, part).stream().toList()
                : null);
        if (replaced == null) {
            // Finished or replaced while this part was stored: these bytes are read by nobody.
            deleteStored(migration, key);
            throw ApiException.of(ErrorCode.MIGRATION_UPLOAD_NOT_OPEN);
        }
        replaced.forEach(earlier -> deleteStored(migration, earlier));
    }

    /**
     * Queues the check once every part has arrived at the size the start said.
     *
     * @throws ApiException {@code MIGRATION_UPLOAD_NOT_OPEN}, {@code MIGRATION_UPLOAD_INCOMPLETE}
     */
    public void finish(UUID operatorId, UUID migrationId, UUID uploadId, HttpServletRequest httpRequest) {
        Migration migration = service.require(migrationId);
        Integer partCount = transactions.execute(status -> {
            if (!lock(migrationId).isUploading(uploadId) || !isUploading(migration, uploadId)) {
                throw ApiException.of(ErrorCode.MIGRATION_UPLOAD_NOT_OPEN);
            }
            List<StoredPart> arrived = parts.inOrder(migrationId);
            if (!new BundleParts(migration.bundleSizeBytes()).arrivedWhole(arrived)) {
                throw ApiException.of(ErrorCode.MIGRATION_UPLOAD_INCOMPLETE);
            }
            migrations.queueCheck(migrationId, operatorId);
            events.publishEvent(new MigrationCheckQueued(migrationId));
            return arrived.size();
        });
        audit.event(PlatformEventType.MIGRATION_BUNDLE_UPLOADED)
                .actor(operatorId)
                .target("migration", migrationId)
                .detail("ref", migration.ref())
                .detail("sizeBytes", migration.bundleSizeBytes())
                .detail("parts", partCount)
                .from(httpRequest)
                .record();
    }

    private HeldBundle lock(UUID migrationId) {
        return migrations.lockBundle(migrationId).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    private static boolean isUploading(Migration migration, UUID uploadId) {
        return migration.bundleState() == BundleState.UPLOADING && uploadId.equals(migration.bundleUploadId())
                && migration.bundleSizeBytes() != null;
    }

    /** A prefix (a whole upload) or one part's key. Never fails the request: the firm's purge takes what is left. */
    private void deleteStored(Migration migration, String keyOrPrefix) {
        try {
            if (keyOrPrefix.endsWith("/")) {
                store.deletePrefix(keyOrPrefix);
            } else {
                store.delete(keyOrPrefix);
            }
        } catch (IOException undeleted) {
            log.warn("Stored parts of migration {} could not be deleted: {}", migration.id(),
                    undeleted.getClass().getName());
        }
    }
}
