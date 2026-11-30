package app.lightmove.api.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.config.MigrationSettings;
import app.lightmove.api.core.storage.service.DocumentStore;
import app.lightmove.api.core.tenant.WorkspaceScope;
import app.lightmove.api.migration.model.CheckClaim;
import app.lightmove.api.migration.service.MigrationBundleCheck;
import app.lightmove.api.migration.service.MigrationCheckWorker;
import app.lightmove.api.positiontemplate.PositionTemplateFlowSupport;
import app.lightmove.api.workspace.service.WorkspacePurge;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * Platform → Migrations, first part (docs/migration-console.md): a migration founds a sandbox nobody is a member of,
 * takes the firm's export in parts, checks it where it is stored and stages its records under the firm's workspace.
 */
@IntegrationTest
class MigrationConsoleIntegrationTest extends PositionTemplateFlowSupport {

    private static final String MIGRATIONS = "/api/v1/platform/migrations";

    @Autowired MigrationCheckWorker worker;
    @Autowired MigrationBundleCheck check;
    @Autowired DocumentStore store;
    @Autowired WorkspacePurge purge;
    @Autowired JdbcTemplate app;

    @Test
    @DisplayName("only a holder of the migration action reaches the console's routes")
    void theConsoleIsThePlatform() throws Exception {
        Firm member = firm("Ordinary Search Partners", "ordinary");

        assertThat(mvc.perform(get(MIGRATIONS).header("Authorization", bearer(member.token()))).andReturn()
                .getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("a migration founds a sandbox beside the firm: its own account founds it, nobody joins it, and it "
            + "draws no trial")
    void aMigrationFoundsAnEmptySandbox() throws Exception {
        String platform = superAdmin();
        Firm meridian = firm("Meridian Search Partners", "yara");
        String firmId = workspaceIdOf(meridian.email());

        JsonNode suggested = getJson(platform, MIGRATIONS + "/firms");
        assertThat(suggested.findValuesAsString("id")).contains(firmId);

        JsonNode created = expect(201, postJson(platform, MIGRATIONS, """
                {"firmWorkspaceId":"%s","source":"BULLHORN","label":" Full backup, Nov 2026 "}""".formatted(firmId)));

        assertThat(created.get("ref").asString()).matches("M-\\d{4}");
        assertThat(created.get("label").asString()).isEqualTo("Full backup, Nov 2026");
        assertThat(created.get("firmName").asString()).isEqualTo("Meridian Search Partners");
        assertThat(created.get("sandboxName").asString()).isEqualTo("Meridian Search Partners (sandbox)");
        assertThat(created.get("bundleState").asString()).isEqualTo("NONE");
        String sandboxId = created.get("sandboxWorkspaceId").asString();

        assertThat(db.queryForObject("SELECT sandbox_for::text FROM app_lm_workspace WHERE id = ?::uuid",
                String.class, sandboxId)).isEqualTo(firmId);
        assertThat(db.queryForObject("""
                SELECT u.kind || ' ' || u.full_name FROM app_lm_workspace w JOIN app_lm_user u ON u.id = w.created_by
                 WHERE w.id = ?::uuid""", String.class, sandboxId))
                .isEqualTo("SERVICE Uncava migration " + created.get("ref").asString());
        assertThat(count("SELECT count(*) FROM app_lm_workspace_member WHERE workspace_id = '" + sandboxId + "'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM app_lm_workspace_subscription WHERE workspace_id = '" + sandboxId
                + "'")).isZero();
        assertThat(count("SELECT count(*) FROM app_lm_audit_event WHERE event_type = 'MIGRATION_CREATED' "
                + "AND target_id = '" + created.get("id").asString() + "' AND workspace_id IS NULL")).isEqualTo(1);

        JsonNode afterwards = getJson(platform, MIGRATIONS + "/firms");
        assertThat(afterwards.findValuesAsString("id")).as("a sandbox is never a firm").doesNotContain(sandboxId);
        assertThat(getJson(platform, MIGRATIONS).findValuesAsString("id")).contains(created.get("id").asString());
    }

    @Test
    @DisplayName("a sandbox cannot be a migration's firm")
    void aSandboxIsNoFirm() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Halden and Co", "halden");
        JsonNode created = create(platform, workspaceIdOf(firm.email()));

        expectRefused(409, "MIGRATION_FIRM_NOT_ELIGIBLE", postJson(platform, MIGRATIONS, """
                {"firmWorkspaceId":"%s","source":"SPREADSHEET","label":"Again"}"""
                .formatted(created.get("sandboxWorkspaceId").asString())));
    }

    @Test
    @DisplayName("an export in two parts is checked where it is stored, and its records are staged under the firm")
    void anExportInPartsIsCheckedAndStaged() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Gulf Talent Partners", "gulf");
        String firmId = workspaceIdOf(firm.email());
        JsonNode created = create(platform, firmId);
        String migrationId = created.get("id").asString();
        byte[] bundle = bundle(MigrationSettings.PART_SIZE_BYTES + 1024);

        String uploadId = uploadBundle(platform, migrationId, bundle);

        JsonNode checked = checked(platform, migrationId);
        assertThat(checked.get("bundleState").asString()).isEqualTo("PASSED");
        assertThat(checked.at("/report/recordCounts/person").asLong()).isEqualTo(2);
        assertThat(checked.at("/report/recordCounts/document").asLong()).isEqualTo(1);
        assertThat(checked.get("bundleSizeBytes").asLong()).isEqualTo(bundle.length);
        assertThat(db.queryForObject("SELECT bundle_sha256 FROM app_lm_migration WHERE id = ?::uuid", String.class,
                migrationId)).isEqualTo(sha256(bundle));
        assertThat(count("SELECT count(*) FROM app_lm_migration_part WHERE migration_id = '" + migrationId + "'"))
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM app_lm_audit_event WHERE event_type = 'MIGRATION_BUNDLE_UPLOADED' "
                + "AND target_id = '" + migrationId + "'")).isEqualTo(1);

        assertThat(count("SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = '" + migrationId
                + "' AND workspace_id = '" + firmId + "' AND state = 'PENDING'")).isEqualTo(4);
        assertThat(db.queryForObject("""
                SELECT payload ->> 'full_name' FROM app_lm_migration_staged_record
                 WHERE migration_id = ?::uuid AND entity = 'person' AND source_id = 'p1'""", String.class, migrationId))
                .isEqualTo("Layla Haddad");
        assertThat(uploadId).isNotBlank();

        String sandboxId = created.get("sandboxWorkspaceId").asString();
        assertThat(WorkspaceScope.call(UUID.fromString(sandboxId), () -> app.queryForObject(
                "SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = ?::uuid", Long.class,
                migrationId))).as("staging is the firm's: another workspace's scope reads none of it").isZero();
        assertThat(WorkspaceScope.call(UUID.fromString(firmId), () -> app.queryForObject(
                "SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = ?::uuid", Long.class,
                migrationId))).isEqualTo(4);
    }

    @Test
    @DisplayName("a NUL character in a record, which JSON allows and jsonb refuses, is dropped rather than failing the "
            + "check")
    void aNulCharacterIsDroppedFromStaging() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Nul Byte Partners", "nul");
        String migrationId = create(platform, workspaceIdOf(firm.email())).get("id").asString();

        uploadBundle(platform, migrationId, zip("""
                {"id":"p1","full_name":"Layla\\u0000 Haddad","extra":{"notes":["a\\u0000b"]}}
                """, null));

        assertThat(checked(platform, migrationId).get("bundleState").asString()).isEqualTo("PASSED");
        assertThat(db.queryForObject("""
                SELECT payload ->> 'full_name' FROM app_lm_migration_staged_record
                 WHERE migration_id = ?::uuid AND source_id = 'p1'""", String.class, migrationId))
                .isEqualTo("Layla Haddad");
    }

    @Test
    @DisplayName("a check whose claim was taken by another, or whose upload was replaced, writes nothing more")
    void aCheckThatLostItsClaimWritesNothing() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Stale Claim Partners", "stale");
        String migrationId = create(platform, workspaceIdOf(firm.email())).get("id").asString();
        uploadBundle(platform, migrationId, bundle(1024));
        assertThat(checked(platform, migrationId).get("bundleState").asString()).isEqualTo("PASSED");
        long staged = count("SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = '"
                + migrationId + "'");
        CheckClaim stale = claimOnly(migrationId);
        // Another instance takes it as stale: the attempt moves on.
        db.update("UPDATE app_lm_migration SET check_attempts = check_attempts + 1 WHERE id = ?::uuid", migrationId);

        check.check(stale);

        assertThat(db.queryForObject("SELECT bundle_state FROM app_lm_migration WHERE id = ?::uuid", String.class,
                migrationId)).isEqualTo("CHECKING");
        assertThat(count("SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = '" + migrationId
                + "'")).as("nothing deleted, nothing added").isEqualTo(staged);
    }

    @Test
    @DisplayName("while a bundle waits for its check no new upload starts, and a part sent after the finish is refused "
            + "and changes nothing the check reads")
    void aFinishedUploadNeverChanges() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Settled Bytes Partners", "settled");
        String migrationId = create(platform, workspaceIdOf(firm.email())).get("id").asString();
        byte[] bundle = bundle(1024);
        String uploadId = uploadBundle(platform, migrationId, bundle);
        checked(platform, migrationId);
        String recorded = db.queryForObject("SELECT storage_key FROM app_lm_migration_part WHERE migration_id = ?::uuid"
                + " AND part_number = 0", String.class, migrationId);
        // Held as queued with no wake, as a check waiting its turn is.
        db.update("UPDATE app_lm_migration SET bundle_state = 'QUEUED' WHERE id = ?::uuid", migrationId);

        expectRefused(409, "MIGRATION_CHECK_RUNNING", startUpload(platform, migrationId, "again.zip", 10));
        byte[] other = Arrays.copyOf(bundle, bundle.length);
        other[0] ^= 1;
        expectRefused(409, "MIGRATION_UPLOAD_NOT_OPEN", putPart(platform, migrationId, uploadId, 0, other));

        assertThat(db.queryForObject("SELECT storage_key FROM app_lm_migration_part WHERE migration_id = ?::uuid"
                + " AND part_number = 0", String.class, migrationId)).isEqualTo(recorded);
        try (InputStream stored = store.open(recorded)) {
            assertThat(stored.readAllBytes()).isEqualTo(bundle);
        }
        db.update("UPDATE app_lm_migration SET bundle_state = 'PASSED' WHERE id = ?::uuid", migrationId);
    }

    @Test
    @DisplayName("a firm deleted before its check stages none of its people, and the check ends failed")
    void aDeletedFirmGetsNothingStaged() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Leaving Search Partners", "leaving");
        String firmId = workspaceIdOf(firm.email());
        String migrationId = create(platform, firmId).get("id").asString();
        byte[] bundle = bundle(1024);
        JsonNode started = expect(201, startUpload(platform, migrationId, "export.zip", bundle.length));
        String uploadId = started.get("uploadId").asString();
        expect(204, putPart(platform, migrationId, uploadId, 0, bundle));
        db.update("UPDATE app_lm_workspace SET status = 'DELETED', deleted_at = now(), "
                + "purge_after = now() + interval '30 days' WHERE id = ?::uuid", firmId);

        expect(204, finish(platform, migrationId, uploadId));

        assertThat(checked(platform, migrationId).get("bundleState").asString()).isEqualTo("FAILED");
        assertThat(count("SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = '" + migrationId
                + "'")).isZero();
        expectRefused(409, "MIGRATION_FIRM_NOT_ELIGIBLE", startUpload(platform, migrationId, "again.zip", 10));
    }

    @Test
    @DisplayName("a firm's purge takes its sandbox with it, which no foreign key's cascade would")
    void theFirmsPurgeTakesItsSandbox() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Closing Search Partners", "closing");
        String firmId = workspaceIdOf(firm.email());
        String sandboxId = create(platform, firmId).get("sandboxWorkspaceId").asString();
        db.update("UPDATE app_lm_workspace SET status = 'DELETED', deleted_at = now() - interval '31 days', "
                + "purge_after = now() - interval '1 day' WHERE id = ?::uuid", firmId);

        purge.purgeDueAt(Instant.now());
        assertThat(db.queryForObject("SELECT purged_at IS NOT NULL FROM app_lm_workspace WHERE id = ?::uuid",
                Boolean.class, firmId)).isTrue();
        assertThat(db.queryForObject("SELECT status FROM app_lm_workspace WHERE id = ?::uuid", String.class,
                sandboxId)).as("deleted as the firm's purge began").isEqualTo("DELETED");

        purge.purgeDueAt(Instant.now());

        assertThat(db.queryForObject("SELECT status || ' ' || (purged_at IS NOT NULL) FROM app_lm_workspace "
                + "WHERE id = ?::uuid", String.class, sandboxId)).isEqualTo("DELETED true");
    }

    @Test
    @DisplayName("a bundle with problems is reported by place and code, never a value, and stages nothing")
    void aBundleWithProblemsStagesNothing() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Northbridge Executive", "north");
        String migrationId = create(platform, workspaceIdOf(firm.email())).get("id").asString();
        byte[] broken = zip("""
                {"id":"p1","full_name":"Layla Haddad","owner_id":"nobody"}
                {"id":"p1","full_name":"Layla Again"}
                """, null);

        uploadBundle(platform, migrationId, broken);
        JsonNode checked = checked(platform, migrationId);
        assertThat(checked.get("bundleState").asString()).isEqualTo("PROBLEMS");
        assertThat(checked.at("/report/problemCount").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(checked.at("/report/problems").findValuesAsString("code"))
                .contains("DUPLICATE_ID", "UNRESOLVED_REFERENCE");
        assertThat(checked.get("report").toString()).doesNotContain("Layla", "nobody");
        assertThat(count("SELECT count(*) FROM app_lm_migration_staged_record WHERE migration_id = '" + migrationId
                + "'")).isZero();
    }

    @Test
    @DisplayName("a part of the wrong size, a finish with a part missing, a part of a replaced upload and a file over "
            + "the limit are each refused")
    void anUploadArrivesWholeOrNotAtAll() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Partial Upload Partners", "partial");
        String migrationId = create(platform, workspaceIdOf(firm.email())).get("id").asString();
        int size = MigrationSettings.PART_SIZE_BYTES + 10;

        expectRefused(413, "MIGRATION_BUNDLE_TOO_LARGE", startUpload(platform, migrationId, "huge.zip",
                3L * 1024 * 1024 * 1024));

        String first = expect(201, startUpload(platform, migrationId, "export.zip", size)).get("uploadId").asString();
        expectRefused(400, "MIGRATION_PART_INVALID", putPart(platform, migrationId, first, 0, new byte[10]));
        expectRefused(400, "MIGRATION_PART_INVALID", putPart(platform, migrationId, first, 2, new byte[10]));
        expect(204, putPart(platform, migrationId, first, 1, new byte[10]));
        expectRefused(409, "MIGRATION_UPLOAD_INCOMPLETE", finish(platform, migrationId, first));

        String second = expect(201, startUpload(platform, migrationId, "export.zip", 10)).get("uploadId").asString();
        expectRefused(409, "MIGRATION_UPLOAD_NOT_OPEN", putPart(platform, migrationId, first, 0, new byte[10]));
        expectRefused(409, "MIGRATION_UPLOAD_NOT_OPEN", finish(platform, migrationId, first));
        assertThat(count("SELECT count(*) FROM app_lm_migration_part WHERE migration_id = '" + migrationId + "'"))
                .as("a new upload starts with no parts").isZero();
        expect(204, putPart(platform, migrationId, second, 0, new byte[10]));
        expect(204, finish(platform, migrationId, second));
    }

    /** Claims this migration's check without running it, leaving every other queued bundle where it is. */
    private CheckClaim claimOnly(String migrationId) {
        return db.queryForObject("""
                UPDATE app_lm_migration
                   SET bundle_state = 'CHECKING', check_claimed_at = now(), check_attempts = check_attempts + 1
                 WHERE id = ?::uuid
                RETURNING id, check_attempts, bundle_upload_id""", (row, index) -> new CheckClaim(
                row.getObject("id", UUID.class), row.getInt("check_attempts"),
                row.getObject("bundle_upload_id", UUID.class)), migrationId);
    }

    /** The finish wakes the worker after commit; this waits for its thread, which checks the oldest bundle first. */
    private JsonNode checked(String platform, String migrationId) throws Exception {
        for (int wait = 0; wait < 300; wait++) {
            JsonNode migration = getJson(platform, MIGRATIONS + "/" + migrationId);
            if (!List.of("QUEUED", "CHECKING").contains(migration.get("bundleState").asString())) {
                return migration;
            }
            worker.wake();
            Thread.sleep(100);
        }
        return getJson(platform, MIGRATIONS + "/" + migrationId);
    }

    private JsonNode create(String platform, String firmId) throws Exception {
        return expect(201, postJson(platform, MIGRATIONS, """
                {"firmWorkspaceId":"%s","source":"BULLHORN","label":"Full backup"}""".formatted(firmId)));
    }

    private String uploadBundle(String platform, String migrationId, byte[] bundle) throws Exception {
        JsonNode started = expect(201, startUpload(platform, migrationId, "export.zip", bundle.length));
        String uploadId = started.get("uploadId").asString();
        int partSize = started.get("partSizeBytes").asInt();
        for (int part = 0; part < started.get("parts").asInt(); part++) {
            byte[] slice = Arrays.copyOfRange(bundle, part * partSize, Math.min(bundle.length, (part + 1) * partSize));
            expect(204, putPart(platform, migrationId, uploadId, part, slice));
        }
        expect(204, finish(platform, migrationId, uploadId));
        return uploadId;
    }

    private MvcResult startUpload(String platform, String migrationId, String fileName, long size) throws Exception {
        return postJson(platform, MIGRATIONS + "/" + migrationId + "/uploads", """
                {"fileName":"%s","sizeBytes":%d}""".formatted(fileName, size));
    }

    private MvcResult putPart(String platform, String migrationId, String uploadId, int part, byte[] bytes)
            throws Exception {
        return mvc.perform(put(MIGRATIONS + "/" + migrationId + "/uploads/" + uploadId + "/parts/" + part)
                .header("Authorization", bearer(platform))
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(bytes)).andReturn();
    }

    private MvcResult finish(String platform, String migrationId, String uploadId) throws Exception {
        return postJson(platform, MIGRATIONS + "/" + migrationId + "/uploads/" + uploadId + "/finish", "");
    }

    private String workspaceIdOf(String email) {
        return db.queryForObject("""
                SELECT m.workspace_id::text FROM app_lm_workspace_member m JOIN app_lm_user u ON u.id = m.user_id
                 WHERE u.email = ?""", String.class, email);
    }

    private long count(String sql) {
        Long count = db.queryForObject(sql, Long.class);
        return count == null ? 0 : count;
    }

    /** Two people and a CV, padded with an incompressible file to the given size so it spans parts. */
    private static byte[] bundle(int atLeast) throws IOException {
        byte[] cv = new byte[atLeast];
        new Random(7).nextBytes(cv);
        return zip("""
                {"id":"p1","full_name":"Layla Haddad"}
                {"id":"p2","full_name":"Omar Said"}
                """, cv);
    }

    private static byte[] zip(String people, byte[] cv) throws IOException {
        long personCount = people.lines().filter(line -> !line.isBlank()).count();
        String documents = cv == null ? "" : """
                {"id":"d1","owner_entity":"person","owner_id":"p1","file":{"sha256":"%s","file_name":"cv.pdf","media_type":"application/pdf","size":%d}}
                """.formatted(sha256(cv), cv.length);
        String files = "\"person\":{\"path\":\"person.jsonl\",\"count\":" + personCount + "}"
                + (cv == null ? "" : ",\"document\":{\"path\":\"document.jsonl\",\"count\":1}")
                + ",\"user\":{\"path\":\"user.jsonl\",\"count\":1}";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            entry(zip, "manifest.json", """
                    {"format":"uncava-migration-bundle","version":1,
                     "source":{"system":"BULLHORN","exported_at":"2026-11-01T09:00:00Z"},"files":{%s}}"""
                    .formatted(files).getBytes(StandardCharsets.UTF_8));
            entry(zip, "user.jsonl", "{\"id\":\"u1\",\"name\":\"Jane Former\"}\n".getBytes(StandardCharsets.UTF_8));
            entry(zip, "person.jsonl", people.getBytes(StandardCharsets.UTF_8));
            if (cv != null) {
                entry(zip, "document.jsonl", documents.getBytes(StandardCharsets.UTF_8));
                zip.setLevel(0);
                entry(zip, "attachments/" + sha256(cv), cv);
            }
        }
        return bytes.toByteArray();
    }

    private static void entry(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
