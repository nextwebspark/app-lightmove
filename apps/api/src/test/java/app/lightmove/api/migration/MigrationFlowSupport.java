package app.lightmove.api.migration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import app.lightmove.api.migration.service.MigrationCheckWorker;
import app.lightmove.api.positiontemplate.PositionTemplateFlowSupport;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** A migration's console flow as the operator drives it: create, upload in parts, and wait for the check. */
public abstract class MigrationFlowSupport extends PositionTemplateFlowSupport {

    protected static final String MIGRATIONS = "/api/v1/platform/migrations";

    @Autowired protected MigrationCheckWorker worker;

    /** The finish wakes the worker after commit; this waits for its thread, which checks the oldest bundle first. */
    protected JsonNode checked(String platform, String migrationId) throws Exception {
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

    protected JsonNode create(String platform, String firmId) throws Exception {
        return expect(201, postJson(platform, MIGRATIONS, """
                {"firmWorkspaceId":"%s","source":"BULLHORN","label":"Full backup"}""".formatted(firmId)));
    }

    protected String uploadBundle(String platform, String migrationId, byte[] bundle) throws Exception {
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

    protected MvcResult startUpload(String platform, String migrationId, String fileName, long size) throws Exception {
        return postJson(platform, MIGRATIONS + "/" + migrationId + "/uploads", """
                {"fileName":"%s","sizeBytes":%d}""".formatted(fileName, size));
    }

    protected MvcResult putPart(String platform, String migrationId, String uploadId, int part, byte[] bytes)
            throws Exception {
        return mvc.perform(put(MIGRATIONS + "/" + migrationId + "/uploads/" + uploadId + "/parts/" + part)
                .header("Authorization", bearer(platform))
                .contentType(MediaType.APPLICATION_OCTET_STREAM).content(bytes)).andReturn();
    }

    protected MvcResult finish(String platform, String migrationId, String uploadId) throws Exception {
        return postJson(platform, MIGRATIONS + "/" + migrationId + "/uploads/" + uploadId + "/finish", "");
    }

    protected String workspaceIdOf(String email) {
        return db.queryForObject("""
                SELECT m.workspace_id::text FROM app_lm_workspace_member m JOIN app_lm_user u ON u.id = m.user_id
                 WHERE u.email = ?""", String.class, email);
    }

    protected long count(String sql) {
        Long count = db.queryForObject(sql, Long.class);
        return count == null ? 0 : count;
    }

    protected static void entry(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    protected static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
