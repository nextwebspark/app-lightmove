package app.lightmove.api.migration.service;

import app.lightmove.api.core.config.MigrationSettings;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.migration.constant.BundleState;
import app.lightmove.api.migration.model.BundleReport;
import app.lightmove.api.migration.model.CheckClaim;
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
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;

/**
 * One claimed check (docs/migration-console.md): the bundle's SHA-256, then {@link BundleValidator}'s report, then, for a
 * bundle with no problems, every record into staging under the firm's workspace. Read where it is stored, part by part.
 * Every part read and every staging batch touches the claim, so a long check is never taken as stale; a check whose
 * claim was taken anyway, or whose upload was replaced, stops at its next touch and writes nothing more.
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

    public void check(CheckClaim claim) {
        Migration migration = migrations.find(claim.migrationId()).orElse(null);
        if (migration == null || !claim.uploadId().equals(migration.bundleUploadId())
                || migration.bundleSizeBytes() == null) {
            return;
        }
        try {
            String sha256 = sha256Of(migration, claim);
            BundleReport report = validator.validate(open(migration, claim), fileNameOf(migration));
            if (!report.isValid()) {
                migrations.finishCheck(claim, BundleState.PROBLEMS, sha256, report);
                log.info("Migration {} bundle checked: {} problems", claim.migrationId(), report.problemCount());
                return;
            }
            long stagedCount = stage(migration, claim);
            migrations.finishCheck(claim, BundleState.PASSED, sha256, report);
            log.info("Migration {} bundle checked and {} records staged", claim.migrationId(), stagedCount);
        } catch (ClaimLost lost) {
            log.info("Migration {} check attempt {} stopped: its claim was taken or its upload replaced",
                    claim.migrationId(), claim.attempt());
        } catch (RuntimeException failed) {
            // The class only, never the message: a failed insert's message can quote the record it carried.
            log.warn("Migration {} bundle check failed: {}", claim.migrationId(), failed.getClass().getName());
            migrations.finishCheck(claim, BundleState.FAILED, null, null);
        }
    }

    /**
     * Staging is replaced whole: a check taken again after its instance stopped finds what the last one staged. Each
     * transaction touches the claim first, holding the migration's row, so no batch lands once another check holds it.
     */
    private long stage(Migration migration, CheckClaim claim) {
        return WorkspaceScope.call(migration.firmWorkspaceId(), () -> {
            transactions.executeWithoutResult(status -> {
                requireClaim(claim);
                staged.deleteAll(migration.firmWorkspaceId(), migration.id());
            });
            List<StagedRecordDraft> batch = new ArrayList<>(STAGING_BATCH);
            long[] count = {0};
            validator.forEachRecord(open(migration, claim), (entity, line, record) -> {
                batch.add(new StagedRecordDraft(entity, record.path("id").asString(), line,
                        withoutNul(record).toString()));
                if (batch.size() == STAGING_BATCH) {
                    count[0] += flush(migration, claim, batch);
                }
            });
            count[0] += flush(migration, claim, batch);
            return count[0];
        });
    }

    private int flush(Migration migration, CheckClaim claim, List<StagedRecordDraft> batch) {
        if (batch.isEmpty()) {
            return 0;
        }
        List<StagedRecordDraft> records = List.copyOf(batch);
        batch.clear();
        transactions.executeWithoutResult(status -> {
            requireClaim(claim);
            staged.insert(migration.firmWorkspaceId(), migration.id(), records);
        });
        return records.size();
    }

    private void requireClaim(CheckClaim claim) {
        if (!migrations.touchCheck(claim)) {
            throw new ClaimLost();
        }
    }

    /**
     * Postgres's jsonb refuses a NUL character, which JSON allows and an old system's notes do carry: the one character
     * staging drops (as {@code PersonVendorRecordStore} does), rather than failing the whole check on it.
     */
    static JsonNode withoutNul(JsonNode node) {
        if (node.isString()) {
            String text = node.asString();
            return text.indexOf('\u0000') < 0 ? node : StringNode.valueOf(text.replace("\u0000", ""));
        }
        if (node instanceof ObjectNode object) {
            object.propertyNames().forEach(name -> object.set(name, withoutNul(object.get(name))));
        } else if (node instanceof ArrayNode array) {
            for (int index = 0; index < array.size(); index++) {
                array.set(index, withoutNul(array.get(index)));
            }
        }
        return node;
    }

    private String sha256Of(Migration migration, CheckClaim claim) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
        try (SeekableByteChannel channel = open(migration, claim)) {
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

    /** Every part fetched touches the claim: the reads are what take a large bundle's time. */
    private SeekableByteChannel open(Migration migration, CheckClaim claim) {
        int partCount = parts.sizesInOrder(migration.id()).size();
        List<String> keys = IntStream.range(0, partCount)
                .mapToObj(part -> migration.partKey(claim.uploadId(), part))
                .toList();
        return new StoredBundleChannel(store, keys, MigrationSettings.PART_SIZE_BYTES, migration.bundleSizeBytes(),
                () -> requireClaim(claim));
    }

    private static String fileNameOf(Migration migration) {
        return migration.bundleFileName() == null ? "bundle.zip" : migration.bundleFileName();
    }

    /** The claim was taken by another instance, or the upload replaced: this check stops and writes nothing. */
    private static final class ClaimLost extends RuntimeException {

        ClaimLost() {
            super(null, null, false, false);
        }
    }
}
