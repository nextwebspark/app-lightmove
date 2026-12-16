package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** V263: every gender and nationality the AI left goes, with every reading; what a person recorded stays. */
class DemographicInferenceRemovalMigrationTest {

    private static final UUID USER = UUID.fromString("00000000-0000-0000-0000-0000000250a1");
    private static final UUID WORKSPACE = UUID.fromString("00000000-0000-0000-0000-0000000250b1");
    private static final UUID CLIENT = UUID.fromString("00000000-0000-0000-0000-0000000250b2");
    private static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-0000000250b3");
    private static final UUID AI_GENDER = UUID.fromString("00000000-0000-0000-0000-0000000250c1");
    private static final UUID AI_NATIONALITY = UUID.fromString("00000000-0000-0000-0000-0000000250c2");
    private static final UUID RECORDED = UUID.fromString("00000000-0000-0000-0000-0000000250c3");
    private static final UUID UNTOUCHED = UUID.fromString("00000000-0000-0000-0000-0000000250c4");

    @Test
    @DisplayName("V263 turns both switches off and clears only the AI's genders, nationalities and readings")
    void clearsWhatTheAiInferred() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))) {
            postgres.start();
            migrateTo(postgres, "262");
            try (Connection connection = connect(postgres)) {
                seed(connection);
            }

            migrateTo(postgres, "263");

            try (Connection connection = connect(postgres)) {
                Map<String, String> aiGender = personOf(connection, AI_GENDER);
                assertThat(aiGender.get("gender")).isNull();
                assertThat(aiGender.get("seniority_level")).isEqualTo("N_MINUS_1");
                assertThat(aiGender.get("fields")).isEqualTo("[\"seniority\"]");
                assertThat(aiGender.get("sources")).isEqualTo(
                        "{\"seniority\": {\"version\": 3, \"promptId\": \"candidate-ai-enrich\"}}");
                assertThat(aiGender.get("version")).isEqualTo("1");

                Map<String, String> aiNationality = personOf(connection, AI_NATIONALITY);
                assertThat(aiNationality.get("nationality")).isNull();
                assertThat(aiNationality.get("gender")).as("a recorded gender beside an AI nationality stays")
                        .isEqualTo("FEMALE");
                assertThat(aiNationality.get("reading")).isNull();
                assertThat(aiNationality.get("fields")).isEqualTo("[]");
                assertThat(aiNationality.get("sources")).isNull();

                Map<String, String> recorded = personOf(connection, RECORDED);
                assertThat(recorded.get("nationality")).as("a confirmed nationality is the person's").isEqualTo("Saudi");
                assertThat(recorded.get("gender")).isEqualTo("MALE");
                assertThat(recorded.get("reading")).as("the reading beside it goes all the same").isNull();
                assertThat(recorded.get("version")).isEqualTo("1");

                Map<String, String> untouched = personOf(connection, UNTOUCHED);
                assertThat(untouched.get("nationality")).isEqualTo("Emirati");
                assertThat(untouched.get("version")).as("a row with nothing to clear is not rewritten").isEqualTo("0");

                Map<String, String> frozen = mappingOf(connection, AI_GENDER);
                assertThat(frozen.get("gender")).isNull();
                assertThat(frozen.get("nationality")).isEqualTo("Omani");
                assertThat(frozen.get("fields")).isEqualTo("[\"seniority\"]");
                assertThat(mappingOf(connection, AI_NATIONALITY).get("nationality")).isNull();
                assertThat(mappingOf(connection, AI_NATIONALITY).get("reading")).isNull();

                assertThat(switchesOf(connection)).isEqualTo("false,false,true,true");
            }
        }
    }

    private static void seed(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO app_lm_user (id, email, full_name) VALUES ('%s', 'inference@example.com', 'Seed User')"""
                    .formatted(USER));
            statement.execute("""
                    INSERT INTO app_lm_workspace (id, name, slug, email_domain, created_by, ai_infer_gender,
                                                  ai_infer_nationality, ai_draft_assessments, ai_enrich_automatically)
                    VALUES ('%s', 'Inference Firm', 'inference-firm', 'example.com', '%s', true, true, true, true)"""
                    .formatted(WORKSPACE, USER));
            statement.execute("""
                    INSERT INTO app_lm_client (id, workspace_id, name, created_by)
                    VALUES ('%s', '%s', 'Group Finance', '%s')""".formatted(CLIENT, WORKSPACE, USER));
            statement.execute("""
                    INSERT INTO app_lm_project (id, workspace_id, client_id, position_title, created_by)
                    VALUES ('%s', '%s', '%s', 'Chief Financial Officer', '%s')"""
                    .formatted(PROJECT, WORKSPACE, CLIENT, USER));
        }
        person(connection, AI_GENDER, "MALE", "Omani", "[\"gender\", \"seniority\"]", """
                {"gender": {"promptId": "candidate-ai-enrich", "version": 3},
                 "seniority": {"promptId": "candidate-ai-enrich", "version": 3}}""", null);
        person(connection, AI_NATIONALITY, "FEMALE", "Emirati", "[\"nationality\"]",
                "{\"nationality\": {\"promptId\": \"candidate-nationality\", \"version\": 2}}",
                "{\"category\": \"Emirati\", \"confidence\": \"high\"}");
        person(connection, RECORDED, "MALE", "Saudi", "[]", null,
                "{\"category\": \"Saudi\", \"confidence\": \"medium\"}");
        person(connection, UNTOUCHED, null, "Emirati", "[]", null, null);
        mapping(connection, AI_GENDER, "MALE", "Omani", "[\"gender\", \"seniority\"]", null);
        mapping(connection, AI_NATIONALITY, "FEMALE", "Emirati", "[\"nationality\"]",
                "{\"category\": \"Emirati\", \"confidence\": \"high\"}");
    }

    private static void person(Connection connection, UUID id, String gender, String nationality, String fields,
                               String sources, String reading) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_person (id, workspace_id, full_name, source, created_by, gender, nationality,
                                           seniority_level, ai_inferred_fields, ai_inferred_by,
                                           ai_nationality_reading)
                VALUES (?, ?, ?, 'MANUAL', ?, ?, ?, 'N_MINUS_1', ?::jsonb, ?::jsonb, ?::jsonb)""")) {
            statement.setObject(1, id);
            statement.setObject(2, WORKSPACE);
            statement.setString(3, "Person " + id);
            statement.setObject(4, USER);
            statement.setString(5, gender);
            statement.setString(6, nationality);
            statement.setString(7, fields);
            statement.setString(8, sources);
            statement.setString(9, reading);
            statement.executeUpdate();
        }
    }

    private static void mapping(Connection connection, UUID person, String gender, String nationality, String fields,
                                String reading) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_project_candidate (project_id, person_id, source, added_by, gender, nationality,
                                                      ai_inferred_fields, ai_nationality_reading)
                VALUES (?, ?, 'MANUAL', ?, ?, ?, ?::jsonb, ?::jsonb)""")) {
            statement.setObject(1, PROJECT);
            statement.setObject(2, person);
            statement.setObject(3, USER);
            statement.setString(4, gender);
            statement.setString(5, nationality);
            statement.setString(6, fields);
            statement.setString(7, reading);
            statement.executeUpdate();
        }
    }

    private static Map<String, String> personOf(Connection connection, UUID id) throws SQLException {
        return rowOf(connection, """
                SELECT gender, nationality, seniority_level, ai_inferred_fields::text AS fields,
                       ai_inferred_by::text AS sources, ai_nationality_reading::text AS reading, version::text AS version
                FROM app_lm_person WHERE id = ?""", id);
    }

    private static Map<String, String> mappingOf(Connection connection, UUID person) throws SQLException {
        return rowOf(connection, """
                SELECT gender, nationality, ai_inferred_fields::text AS fields,
                       ai_nationality_reading::text AS reading
                FROM app_lm_project_candidate WHERE person_id = ?""", person);
    }

    private static Map<String, String> rowOf(Connection connection, String sql, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                Map<String, String> row = new HashMap<>();
                for (int column = 1; column <= rows.getMetaData().getColumnCount(); column++) {
                    row.put(rows.getMetaData().getColumnLabel(column), rows.getString(column));
                }
                return row;
            }
        }
    }

    private static String switchesOf(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("""
                     SELECT concat_ws(',', ai_infer_gender::text, ai_infer_nationality::text,
                                      ai_draft_assessments::text, ai_enrich_automatically::text)
                     FROM app_lm_workspace WHERE id = '%s'""".formatted(WORKSPACE))) {
            rows.next();
            return rows.getString(1);
        }
    }

    private static void migrateTo(PostgreSQLContainer postgres, String target) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .placeholders(Map.of("iam_user", ""))
                .target(target)
                .load()
                .migrate();
    }

    private static Connection connect(PostgreSQLContainer postgres) throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }
}
