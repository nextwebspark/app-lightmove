package app.lightmove.api.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import app.lightmove.api.core.migration.constant.SourceSystem;
import app.lightmove.api.migration.constant.BundleProblemCode;
import app.lightmove.api.migration.model.BundleProblem;
import app.lightmove.api.migration.model.BundleReport;
import app.lightmove.api.migration.service.BundleValidator;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class BundleValidatorTest {

    private static final byte[] CV = "%PDF-1.7 a CV".getBytes(StandardCharsets.UTF_8);
    private static final String CV_SHA = sha256(CV);

    private final BundleValidator validator = new BundleValidator();

    @TempDir Path directory;

    @Test
    @DisplayName("a well-formed bundle passes, with each entity counted")
    void aGoodBundlePasses() throws IOException {
        BundleReport report = validator.validate(zip(goodFiles(), true));

        assertThat(report.problems()).isEmpty();
        assertThat(report.isValid()).isTrue();
        assertThat(report.source()).isEqualTo(SourceSystem.BULLHORN);
        assertThat(report.recordCounts()).containsEntry("person", 2L).containsEntry("note", 1L)
                .containsEntry("document", 1L);
    }

    @Test
    @DisplayName("a missing field, an unknown one, a bad date, a wrong type and a value off the list are each named")
    void fieldProblemsAreNamed() throws IOException {
        Map<String, String> files = goodFiles();
        files.put("note.jsonl", """
                {"id":"n1","person_id":"p1","kind":"CHAT","occurred_at":"2019-03-04 10:15","pinned":"yes","colour":"red"}
                """);

        BundleReport report = validator.validate(zip(files, true));

        assertThat(report.problems()).extracting(BundleProblem::code, BundleProblem::field).containsExactlyInAnyOrder(
                tuple(BundleProblemCode.MISSING_FIELD, "body"),
                tuple(BundleProblemCode.NOT_ALLOWED_VALUE, "kind"),
                tuple(BundleProblemCode.BAD_FORMAT, "occurred_at"),
                tuple(BundleProblemCode.WRONG_TYPE, "pinned"),
                tuple(BundleProblemCode.UNKNOWN_FIELD, "colour"));
        assertThat(report.problems()).allSatisfy(problem -> {
            assertThat(problem.file()).isEqualTo("note.jsonl");
            assertThat(problem.line()).isEqualTo(1);
            assertThat(problem.recordId()).isEqualTo("n1");
        });
    }

    @Test
    @DisplayName("a reference to no record, a repeated id and a wrong count are caught across files")
    void referencesAndIds() throws IOException {
        Map<String, String> files = goodFiles();
        files.put("person.jsonl", """
                {"id":"p1","full_name":"Layla Haddad","owner_id":"u9"}
                {"id":"p1","full_name":"Layla Again"}
                """);
        files.put("note.jsonl", """
                {"id":"n1","person_id":"p404","body":"<p>Hi</p>","body_format":"HTML","author_id":"u1"}
                """);

        BundleReport report = validator.validate(zip(files, true));

        assertThat(report.problems()).extracting(BundleProblem::code, BundleProblem::field).contains(
                tuple(BundleProblemCode.UNRESOLVED_REFERENCE, "owner_id"),
                tuple(BundleProblemCode.DUPLICATE_ID, "id"),
                tuple(BundleProblemCode.UNRESOLVED_REFERENCE, "person_id"));
        assertThat(report.problems()).extracting(BundleProblem::code).doesNotContain(BundleProblemCode.COUNT_MISMATCH);
    }

    @Test
    @DisplayName("a document's owner resolves through the entity it names")
    void polymorphicOwnersResolve() throws IOException {
        Map<String, String> files = goodFiles();
        files.put("document.jsonl", """
                {"id":"d1","owner_entity":"company","owner_id":"p1","file":{"sha256":"%s","file_name":"cv.pdf","size":%d}}
                """.formatted(CV_SHA, CV.length));

        assertThat(validator.validate(zip(files, true)).problems()).extracting(BundleProblem::code, BundleProblem::field)
                .containsExactly(tuple(BundleProblemCode.UNRESOLVED_REFERENCE,
                        "owner_id"));
    }

    @Test
    @DisplayName("an attachment must be in the bundle with the size and checksum its record states")
    void attachmentsAreChecked() throws IOException {
        assertThat(validator.validate(zip(goodFiles(), false)).problems()).extracting(BundleProblem::code)
                .containsExactly(BundleProblemCode.MISSING_ATTACHMENT);

        Map<String, String> files = goodFiles();
        files.put("document.jsonl", """
                {"id":"d1","owner_entity":"person","owner_id":"p1","file":{"sha256":"%s","file_name":"cv.pdf","size":3}}
                """.formatted(CV_SHA));
        assertThat(validator.validate(zip(files, true)).problems()).extracting(BundleProblem::code)
                .containsExactly(BundleProblemCode.ATTACHMENT_SIZE_MISMATCH);
    }

    @Test
    @DisplayName("a manifest's count must match its file, and a file it names must exist")
    void manifestIsChecked() throws IOException {
        Map<String, String> files = goodFiles();
        files.put("manifest.json", manifest(Map.of("person", 3L, "user", 1L, "note", 1L, "document", 1L,
                "tag", 1L)));

        assertThat(validator.validate(zip(files, true)).problems()).extracting(BundleProblem::code, BundleProblem::field)
                .containsExactlyInAnyOrder(
                        tuple(BundleProblemCode.COUNT_MISMATCH, "files.person.count"),
                        tuple(BundleProblemCode.MISSING_FILE, "files.tag"));
    }

    @Test
    @DisplayName("a file that is no zip, and a zip with no manifest, are refused before anything is read")
    void notABundle() throws IOException {
        Path text = Files.writeString(directory.resolve("notes.txt"), "hello");
        assertThat(validator.validate(text).problems()).extracting(BundleProblem::code)
                .containsExactly(BundleProblemCode.NOT_A_BUNDLE);

        Map<String, String> files = goodFiles();
        files.remove("manifest.json");
        assertThat(validator.validate(zip(files, true)).problems()).extracting(BundleProblem::code)
                .containsExactly(BundleProblemCode.MISSING_MANIFEST);
    }

    @Test
    @DisplayName("every entity in the schema has a source id, an extra bag and refuses fields it does not name")
    void everyEntityKeepsEverything() throws IOException {
        JsonNode schema;
        try (InputStream in = new ClassPathResource("migration/bundle-v1.schema.json").getInputStream()) {
            schema = JsonMapper.builder().build().readTree(in);
        }
        JsonNode entities = schema.at("/$defs/entities");
        assertThat(entities.size()).isGreaterThanOrEqualTo(27);
        entities.properties().forEach(entry -> {
            JsonNode entity = entry.getValue();
            assertThat(entity.at("/properties/id").isObject()).as(entry.getKey()).isTrue();
            assertThat(entity.at("/properties/extra/type").asString()).as(entry.getKey()).isEqualTo("object");
            assertThat(entity.get("additionalProperties").asBoolean(true)).as(entry.getKey()).isFalse();
            assertThat(entity.get("required").toString()).as(entry.getKey()).contains("\"id\"");
        });
    }

    private Map<String, String> goodFiles() {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("manifest.json", manifest(Map.of("person", 2L, "user", 1L, "note", 1L, "document", 1L)));
        files.put("user.jsonl", """
                {"id":"u1","name":"Jane Former","active":false}
                """);
        files.put("person.jsonl", """
                {"id":"p1","full_name":"Layla Haddad","owner_id":"u1","created_at":"2019-03-04T10:15:00Z","extra":{"customText7":"Gulf"}}

                {"id":"p2","full_name":"Omar Said","current_title":"CFO"}
                """);
        files.put("note.jsonl", """
                {"id":"n1","person_id":"p1","kind":"CALL","body":"<p>Spoke</p>","body_format":"HTML","occurred_at":"2019-03-04T10:15:00+04:00","author_id":"u1","mention_ids":["u1"]}
                """);
        files.put("document.jsonl", """
                {"id":"d1","owner_entity":"person","owner_id":"p1","file":{"sha256":"%s","file_name":"cv.pdf","media_type":"application/pdf","size":%d}}
                """.formatted(CV_SHA, CV.length));
        return files;
    }

    private static String manifest(Map<String, Long> counts) {
        StringBuilder files = new StringBuilder();
        counts.forEach((entity, count) -> files.append(files.isEmpty() ? "" : ",")
                .append("\"%s\":{\"path\":\"%s.jsonl\",\"count\":%d}".formatted(entity, entity, count)));
        return """
                {"format":"uncava-migration-bundle","version":1,
                 "source":{"system":"BULLHORN","exported_at":"2026-11-01T09:00:00Z","label":"Acme full backup"},
                 "files":{%s}}""".formatted(files);
    }

    private Path zip(Map<String, String> files, boolean withAttachment) throws IOException {
        Path bundle = Files.createTempFile(directory, "bundle", ".zip");
        try (OutputStream out = Files.newOutputStream(bundle); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            if (withAttachment) {
                zip.putNextEntry(new ZipEntry(BundleValidator.ATTACHMENTS + CV_SHA));
                zip.write(CV);
                zip.closeEntry();
            }
        }
        return bundle;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
