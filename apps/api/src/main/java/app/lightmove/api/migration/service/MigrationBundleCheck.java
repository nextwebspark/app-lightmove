package app.lightmove.api.migration.service;

import app.lightmove.api.core.config.MigrationSettings;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.migration.constant.BundleState;
import app.lightmove.api.migration.model.BundleReport;
import app.lightmove.api.migration.model.Migration;
import app.lightmove.api.migration.model.StagedRecordDraft;
import app.lightmove.api.migration.repository.MigrationPartRepository;
import app.lightmove.api.migration.repository.MigrationRepository;
import app.lightmove.api.migration.repository.StagedRecordRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * One claimed check (docs/migration-console.md): the bundle's SHA-256, then {@link BundleValidator}'s report, then, for a
 * bundle with no problems, every record into staging under the firm's workspace. Read where it is stored, part by part.
 * The check touches its claim as it goes, so a long one is never taken as stale by another instance.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MigrationBundleCheck {

    static final int STAGING_BATCH = 500;

    private final MigrationRepository migrations;
    private final MigrationPartRepository parts;
    private final StagedRecordRepository staged;
    private final BundleValidator validator;
    private final DocumentStore store;
    private final TransactionTemplate transactions;

    public void check(UUID migrationId) {
        Migration migration = migrations.find(migrationId).orElse(null);
        if (migration == null || migration.bundleUploadId() == null || migration.bundleSizeBytes() == null) {
            return;
        }
        try {
            String sha256 = sha256Of(migration);
            migrations.touchCheck(migrationId);
            BundleReport report = validator.validate(open(migration), fileNameOf(migration));
            migrations.touchCheck(migrationId);
            if (!report.isValid()) {
                migrations.finishCheck(migrationId, BundleState.PROBLEMS, sha256, report);
                log.info("Migration {} bundle checked: {} problems", migrationId, report.problemCount());
                return;
            }
            long stagedCount = stage(migration);
            migrations.finishCheck(migrationId, BundleState.PASSED, sha256, report);
            log.info("Migration {} bundle checked and {} records staged", migrationId, stagedCount);
        } catch (RuntimeException failed) {
            // The message only: a parse failure's cause can quote the record it could not read.
            log.warn("Migration {} bundle check failed: {}", migrationId, failed.getMessage());
            migrations.finishCheck(migrationId, BundleState.FAILED, null, null);
        }
    }

    /** Staging is replaced whole: a check taken again after its instance stopped finds what the last one staged. */
    private long stage(Migration migration) {
        UUID firm = migration.firmWorkspaceId();
        return WorkspaceScope.call(firm, () -> {
            transactions.executeWithoutResult(status -> staged.deleteAll(firm, migration.id()));
            List<StagedRecordDraft> batch = new ArrayList<>(STAGING_BATCH);
            long[] count = {0};
            validator.forEachRecord(open(migration), (entity, line, record) -> {
                batch.add(new StagedRecordDraft(entity, record.path("id").asString(), line, record.toString()));
                if (batch.size() == STAGING_BATCH) {
                    count[0] += flush(migration, batch);
                }
            });
            count[0] += flush(migration, batch);
            return count[0];
        });
    }

    private int flush(Migration migration, List<StagedRecordDraft> batch) {
        if (batch.isEmpty()) {
            return 0;
        }
        List<StagedRecordDraft> records = List.copyOf(batch);
        batch.clear();
        transactions.executeWithoutResult(status -> staged.insert(migration.firmWorkspaceId(), migration.id(),
                records));
        migrations.touchCheck(migration.id());
        return records.size();
    }

    private String sha256Of(Migration migration) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
        try (SeekableByteChannel channel = open(migration)) {
            ByteBuffer buffer = ByteBuffer.allocate(64 * 1024);
            while (channel.read(buffer) != -1) {
                buffer.flip();
                digest.update(buffer);
                buffer.clear();
            }
        } catch (IOException unread) {
            throw new UncheckedIOException("The bundle could not be read", unread);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private SeekableByteChannel open(Migration migration) {
        int partCount = parts.sizesInOrder(migration.id()).size();
        List<String> keys = IntStream.range(0, partCount)
                .mapToObj(part -> migration.partKey(migration.bundleUploadId(), part))
                .toList();
        return new StoredBundleChannel(store, keys, MigrationSettings.PART_SIZE_BYTES, migration.bundleSizeBytes());
    }

    private static String fileNameOf(Migration migration) {
        return migration.bundleFileName() == null ? "bundle.zip" : migration.bundleFileName();
    }
}
