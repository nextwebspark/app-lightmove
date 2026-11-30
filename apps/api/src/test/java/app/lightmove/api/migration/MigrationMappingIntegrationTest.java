package app.lightmove.api.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import app.lightmove.api.IntegrationTest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/**
 * The Map step (docs/migration-console.md, M4): each source status, user, tag and person field is proposed an answer
 * from the firm's own catalogue, the operator's choice is checked against it, and the dry run waits on what is left.
 */
@IntegrationTest
class MigrationMappingIntegrationTest extends MigrationFlowSupport {

    @Test
    @DisplayName("there is nothing to map before the bundle has passed its check")
    void mappingWaitsForTheCheck() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Early Map Partners", "early");
        String migrationId = create(platform, workspaceIdOf(firm.email())).get("id").asString();

        expectRefused(409, "MIGRATION_NOT_CHECKED", mvc.perform(get(MIGRATIONS + "/" + migrationId + "/mapping")
                .header("Authorization", bearer(platform))).andReturn());
    }

    @Test
    @DisplayName("statuses, users, tags and fields are proposed from the firm's catalogue, and a status or a user "
            + "with no answer is left")
    void answersAreProposedFromTheFirmsCatalogue() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Meridian Map Partners", "yara");
        String firmId = workspaceIdOf(firm.email());
        getJson(firm.token(), "/api/v1/candidate-tags");
        String migrationId = checkedMigration(platform, firmId, firm.email());

        JsonNode mapping = getJson(platform, MIGRATIONS + "/" + migrationId + "/mapping");

        JsonNode yara = row(mapping.get("people"), "u1");
        assertThat(yara.get("target").asString()).isEqualTo("MEMBER");
        assertThat(yara.get("targetDetail").asString()).isEqualTo(userIdOf(firm.email()));
        assertThat(yara.get("matchedByEmail").asBoolean()).isTrue();
        assertThat(yara.get("count").asLong()).as("notes she wrote").isEqualTo(2);
        assertThat(row(mapping.get("people"), "u2").get("target").asString()).isEqualTo("FORMER_COLLEAGUE");

        assertThat(row(mapping.get("stages"), "Identified").get("target").asString()).isEqualTo("identified");
        assertThat(row(mapping.get("stages"), "Identified").get("left").asBoolean()).isFalse();
        assertThat(row(mapping.get("stages"), "Client Interview 2").get("target").isNull()).isTrue();
        assertThat(row(mapping.get("stages"), "Client Interview 2").get("left").asBoolean()).isTrue();
        JsonNode notInterested = row(mapping.get("stages"), "Not interested");
        assertThat(notInterested.get("target").asString()).isEqualTo("notInterested");
        assertThat(notInterested.get("left").asBoolean()).as("its reason is still to choose").isTrue();

        assertThat(row(mapping.get("tags"), "t1").get("target").asString()).isEqualTo("EXISTING");
        assertThat(row(mapping.get("tags"), "t1").get("targetDetail").asString()).isEqualTo("Passive");
        assertThat(row(mapping.get("tags"), "t2").get("target").asString()).isEqualTo("NEW");

        assertThat(row(mapping.get("fields"), "Job Title").get("target").asString()).isEqualTo("TITLE");
        assertThat(row(mapping.get("fields"), "customText7").get("target").asString()).isEqualTo("KEEP");
        assertThat(row(mapping.get("fields"), "Personal email").get("samples").toString())
                .contains("khalid.alharbi@…").doesNotContain("example.com");

        assertThat(mapping.get("left").asInt()).isEqualTo(2);
        assertThat(mapping.get("total").asInt()).isEqualTo(mapping.get("mapped").asInt() + 2);
        assertThat(mapping.get("memberOptions").toString()).doesNotContain("@");
        assertThat(mapping.at("/stageOptions/0/statuses/0/key").asString()).isNotBlank();
    }

    @Test
    @DisplayName("a choice the firm does not offer is refused; a reason makes a status that offers them mapped; the "
            + "audit names keys, never an address")
    void choicesAreCheckedAgainstTheFirm() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Gulf Map Partners", "huda");
        String migrationId = checkedMigration(platform, workspaceIdOf(firm.email()), firm.email());
        String mapping = MIGRATIONS + "/" + migrationId + "/mapping";
        getJson(platform, mapping);

        expectRefused(400, "MIGRATION_MAPPING_INVALID", decide(platform, mapping, "STAGE", "Client Interview 2",
                "noSuchStatus", null));
        expectRefused(400, "MIGRATION_MAPPING_INVALID", decide(platform, mapping, "STAGE", "Not interested",
                "notInterested", "anotherOffer"));
        expectRefused(400, "MIGRATION_MAPPING_INVALID", decide(platform, mapping, "USER", "u2", "MEMBER",
                UUID.randomUUID().toString()));
        expectRefused(400, "MIGRATION_MAPPING_INVALID", decide(platform, mapping, "STAGE", "Never in the export",
                "identified", null));

        expect(200, decide(platform, mapping, "STAGE", "Client Interview 2", "identified", null));
        JsonNode answered = expect(200, decide(platform, mapping, "STAGE", "Not interested", "notInterested",
                "timing"));

        assertThat(answered.get("left").asInt()).isZero();
        assertThat(row(answered.get("stages"), "Not interested").get("decidedByName").asString())
                .isEqualTo("Alok Kumar");
        assertThat(db.queryForObject("""
                SELECT string_agg(metadata::text, ' ') FROM app_lm_audit_event
                 WHERE event_type = 'MIGRATION_MAPPING_CHANGED' AND target_id = ?""", String.class, migrationId))
                .contains("Not interested", "timing").doesNotContain("@");
    }

    @Test
    @DisplayName("the answers survive a new upload of the export")
    void answersSurviveANewUpload() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Second Upload Partners", "second");
        String firmId = workspaceIdOf(firm.email());
        String migrationId = checkedMigration(platform, firmId, firm.email());
        String mapping = MIGRATIONS + "/" + migrationId + "/mapping";
        getJson(platform, mapping);
        expect(200, decide(platform, mapping, "USER", "u2", "UNNAMED", null));

        uploadBundle(platform, migrationId, bundle(firm.email()));
        assertThat(checked(platform, migrationId).get("bundleState").asString()).isEqualTo("PASSED");

        JsonNode again = getJson(platform, mapping);
        assertThat(row(again.get("people"), "u2").get("target").asString()).isEqualTo("UNNAMED");
        assertThat(row(again.get("people"), "u2").get("decidedByName").isNull()).isFalse();
    }

    @Test
    @DisplayName("a proposal follows the firm's catalogue as it changes, an operator's answer stays, and a field name "
            + "too long to keep or a tag given to nobody is not listed")
    void proposalsFollowTheCatalogueAndAnswersStay() throws Exception {
        String platform = superAdmin();
        Firm firm = firm("Growing Map Partners", "growing");
        String migrationId = checkedMigration(platform, workspaceIdOf(firm.email()), firm.email());
        String mapping = MIGRATIONS + "/" + migrationId + "/mapping";
        JsonNode first = getJson(platform, mapping);
        assertThat(row(first.get("tags"), "t2").get("target").asString()).isEqualTo("NEW");
        expect(200, decide(platform, mapping, "TAG", "t1", "SKIP", null));

        expect(201, postJson(firm.token(), "/api/v1/candidate-tags", """
                {"label":"2019 Energy List"}"""));
        expect(201, postJson(firm.token(), "/api/v1/candidate-tags", """
                {"label":"Passive two"}"""));

        JsonNode again = getJson(platform, mapping);
        assertThat(row(again.get("tags"), "t2").get("target").asString()).isEqualTo("EXISTING");
        assertThat(row(again.get("tags"), "t2").get("targetDetail").asString()).isEqualTo("2019 Energy List");
        assertThat(row(again.get("tags"), "t1").get("target").asString()).as("the operator's").isEqualTo("SKIP");
        assertThat(again.get("tags").findValuesAsString("sourceKey")).doesNotContain("t3");
        assertThat(again.get("fields").findValuesAsString("sourceKey")).noneMatch(key -> key.length() > 300);
    }

    private String checkedMigration(String platform, String firmId, String memberEmail) throws Exception {
        String migrationId = create(platform, firmId).get("id").asString();
        uploadBundle(platform, migrationId, bundle(memberEmail));
        assertThat(checked(platform, migrationId).get("bundleState").asString()).isEqualTo("PASSED");
        return migrationId;
    }

    private MvcResult decide(String platform, String mapping, String kind, String sourceKey, String target,
                             String detail) throws Exception {
        String body = """
                {"kind":"%s","sourceKey":"%s","target":"%s"%s}""".formatted(kind, sourceKey, target,
                detail == null ? "" : ",\"targetDetail\":\"" + detail + "\"");
        return mvc.perform(put(mapping).header("Authorization", bearer(platform))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    private String userIdOf(String email) {
        return db.queryForObject("SELECT id::text FROM app_lm_user WHERE email = ?", String.class, email);
    }

    private static JsonNode row(JsonNode rows, String sourceKey) {
        for (JsonNode row : rows) {
            if (row.get("sourceKey").asString().equals(sourceKey)) {
                return row;
            }
        }
        throw new AssertionError("no row " + sourceKey + " in " + rows);
    }

    /** Two users, one the firm's member by a differently cased address; three statuses; two tags; a few fields. */
    private static byte[] bundle(String memberEmail) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("user", """
                {"id":"u1","name":"Yara Haddad","email":"%s"}
                {"id":"u2","name":"Leila Mansour","email":"leila@old-firm.example"}
                """.formatted(memberEmail.toUpperCase()));
        files.put("person", """
                {"id":"p1","full_name":"Khalid Al Harbi","extra":{"customText7":"Energy","Job Title":"CFO","Personal email":"khalid.alharbi@example.com","%s":"long"}}
                {"id":"p2","full_name":"Fatima Al Mazrouei"}
                {"id":"p3","full_name":"Rajesh Menon"}
                """.formatted("q".repeat(301)));
        files.put("position", """
                {"id":"j1","title":"Chief Financial Officer"}
                """);
        files.put("candidacy", """
                {"id":"c1","position_id":"j1","person_id":"p1","stage":"Identified"}
                {"id":"c2","position_id":"j1","person_id":"p2","stage":"Submitted","status":"Client Interview 2"}
                {"id":"c3","position_id":"j1","person_id":"p3","stage":"Rejected","status":"Not interested"}
                """);
        files.put("note", """
                {"id":"n1","person_id":"p1","body":"Spoke about the role","author_id":"u1"}
                {"id":"n2","person_id":"p2","body":"Left a message","author_id":"u1"}
                """);
        files.put("tag", """
                {"id":"t1","name":"passive"}
                {"id":"t2","name":"2019 energy list"}
                {"id":"t3","name":"Company only"}
                """);
        files.put("tagging", """
                {"id":"g1","tag_id":"t1","target_entity":"person","target_id":"p1"}
                {"id":"g2","tag_id":"t2","target_entity":"person","target_id":"p2"}
                """);
        StringBuilder manifestFiles = new StringBuilder();
        files.forEach((entity, lines) -> manifestFiles.append(manifestFiles.isEmpty() ? "" : ",")
                .append("\"%s\":{\"path\":\"%s.jsonl\",\"count\":%d}".formatted(entity, entity,
                        lines.lines().filter(line -> !line.isBlank()).count())));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            entry(zip, "manifest.json", """
                    {"format":"uncava-migration-bundle","version":1,
                     "source":{"system":"BULLHORN","exported_at":"2026-11-01T09:00:00Z"},"files":{%s}}"""
                    .formatted(manifestFiles).getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, String> file : files.entrySet()) {
                entry(zip, file.getKey() + ".jsonl", file.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
        return bytes.toByteArray();
    }
}
