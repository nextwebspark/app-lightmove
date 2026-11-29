package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/**
 * V264: V263's clears run again, then a held nationality becomes a citizenship code, a Gulf one sets local-national
 * status, and the rest is cleared.
 */
class LocalNationalMigrationTest {

    private static final UUID USER = UUID.fromString("00000000-0000-0000-0000-0000000264a1");
    private static final UUID WORKSPACE = UUID.fromString("00000000-0000-0000-0000-0000000264b1");
    private static final UUID CLIENT = UUID.fromString("00000000-0000-0000-0000-0000000264b2");
    private static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-0000000264b3");

    @Test
    @DisplayName("V264 maps Gulf demonyms to a code and a local-national status, countries to codes, clears the rest")
    void convertsHeldNationalities() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))) {
            postgres.start();
            migrateTo(postgres, "263");
            Map<String, UUID> people = new HashMap<>();
            try (Connection connection = connect(postgres)) {
                seed(connection);
                for (String nationality : new String[] {"Emirati", " saudi ", "Qatari", "Western expat", "Egyptian",
                        "United Kingdom", "india", "AE", "Martian", "US", "Arab expat, non-GCC"}) {
                    people.put(nationality, person(connection, nationality));
                }
                people.put("none", person(connection, null));
                // Flagged as the AI's after V263 ran, by a revision still serving through its deploy.
                people.put("reflagged", flagged(connection, "Emirati", "FEMALE"));
                mapping(connection, people.get("Qatari"), "Bahraini");
                mapping(connection, people.get("Western expat"), "South Asian");
                mapping(connection, people.get("Egyptian"), "Jordanian");
            }

            migrateTo(postgres, "264");

            try (Connection connection = connect(postgres)) {
                assertThat(personOf(connection, people.get("Emirati")))
                        .containsEntry("nationality", "AE").containsEntry("local_national", "UAE_NATIONAL")
                        .containsEntry("version", "1");
                assertThat(personOf(connection, people.get(" saudi ")))
                        .containsEntry("nationality", "SA").containsEntry("local_national", "KSA_NATIONAL");
                assertThat(personOf(connection, people.get("Qatari")))
                        .containsEntry("nationality", "QA").containsEntry("local_national", "OTHER_GCC_NATIONAL");
                assertThat(personOf(connection, people.get("Western expat")))
                        .containsEntry("nationality", null).containsEntry("local_national", null)
                        .containsEntry("version", "1");
                assertThat(personOf(connection, people.get("Arab expat, non-GCC"))).containsEntry("nationality", null);
                assertThat(personOf(connection, people.get("Egyptian")))
                        .containsEntry("nationality", "EG").containsEntry("local_national", null);
                assertThat(personOf(connection, people.get("United Kingdom"))).containsEntry("nationality", "GB");
                assertThat(personOf(connection, people.get("india"))).containsEntry("nationality", "IN");
                assertThat(personOf(connection, people.get("AE")))
                        .as("a code already held is a UAE citizen, so a UAE national")
                        .containsEntry("nationality", "AE").containsEntry("local_national", "UAE_NATIONAL");
                assertThat(personOf(connection, people.get("Martian")))
                        .containsEntry("nationality", null).containsEntry("version", "1");
                assertThat(personOf(connection, people.get("US")))
                        .as("a code outside the Gulf is already what V264 writes")
                        .containsEntry("nationality", "US").containsEntry("version", "0");
                assertThat(personOf(connection, people.get("none"))).containsEntry("version", "0");
                assertThat(personOf(connection, people.get("reflagged")))
                        .as("a guess re-flagged during V263's deploy is cleared before it could become a code")
                        .containsEntry("nationality", null).containsEntry("local_national", null)
                        .containsEntry("gender", null).containsEntry("fields", "[]")
                        .containsEntry("sources", null).containsEntry("reading", null);
                assertThat(mappingOf(connection, people.get("reflagged"))).isNull();

                assertThat(mappingOf(connection, people.get("Qatari"))).isEqualTo("BH");
                assertThat(mappingOf(connection, people.get("Western expat"))).isNull();
                assertThat(mappingOf(connection, people.get("Egyptian"))).isEqualTo("JO");

                assertThatThrownBy(() -> person(connection, "Emirati"))
                        .as("a nationality is a code from here on").isInstanceOf(SQLException.class);
                try (Statement statement = connection.createStatement()) {
                    assertThatThrownBy(() -> statement.executeUpdate(
                            "UPDATE app_lm_person SET local_national = 'EMIRATI' WHERE id = '%s'"
                                    .formatted(people.get("US"))))
                            .isInstanceOf(SQLException.class);
                }
            }
        }
    }

    private static void seed(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO app_lm_user (id, email, full_name)
                    VALUES ('%s', 'citizenship@example.com', 'Seed User')"""
                    .formatted(USER));
            statement.execute("""
                    INSERT INTO app_lm_workspace (id, name, slug, email_domain, created_by)
                    VALUES ('%s', 'Citizenship Firm', 'citizenship-firm', 'example.com', '%s')"""
                    .formatted(WORKSPACE, USER));
            statement.execute("""
                    INSERT INTO app_lm_client (id, workspace_id, name, created_by)
                    VALUES ('%s', '%s', 'Group Finance', '%s')""".formatted(CLIENT, WORKSPACE, USER));
            statement.execute("""
                    INSERT INTO app_lm_project (id, workspace_id, client_id, position_title, created_by)
                    VALUES ('%s', '%s', '%s', 'Chief Financial Officer', '%s')"""
                    .formatted(PROJECT, WORKSPACE, CLIENT, USER));
        }
    }

    private static UUID person(Connection connection, String nationality) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_person (id, workspace_id, full_name, source, created_by, nationality)
                VALUES (?, ?, ?, 'MANUAL', ?, ?)""")) {
            statement.setObject(1, id);
            statement.setObject(2, WORKSPACE);
            statement.setString(3, "Person " + id);
            statement.setObject(4, USER);
            statement.setString(5, nationality);
            statement.executeUpdate();
        }
        return id;
    }

    private static UUID flagged(Connection connection, String nationality, String gender) throws SQLException {
        UUID id = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_person (id, workspace_id, full_name, source, created_by, nationality, gender,
                                           ai_inferred_fields, ai_inferred_by, ai_nationality_reading)
                VALUES (?, ?, ?, 'MANUAL', ?, ?, ?, '["gender", "nationality"]'::jsonb,
                        '{"nationality": {"promptId": "candidate-nationality", "version": 2}}'::jsonb,
                        '{"category": "Emirati", "confidence": "high"}'::jsonb)""")) {
            statement.setObject(1, id);
            statement.setObject(2, WORKSPACE);
            statement.setString(3, "Person " + id);
            statement.setObject(4, USER);
            statement.setString(5, nationality);
            statement.setString(6, gender);
            statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_project_candidate (project_id, person_id, source, added_by, nationality,
                                                      ai_inferred_fields)
                VALUES (?, ?, 'MANUAL', ?, ?, '["nationality"]'::jsonb)""")) {
            statement.setObject(1, PROJECT);
            statement.setObject(2, id);
            statement.setObject(3, USER);
            statement.setString(4, nationality);
            statement.executeUpdate();
        }
        return id;
    }

    private static void mapping(Connection connection, UUID person, String nationality) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_project_candidate (project_id, person_id, source, added_by, nationality)
                VALUES (?, ?, 'MANUAL', ?, ?)""")) {
            statement.setObject(1, PROJECT);
            statement.setObject(2, person);
            statement.setObject(3, USER);
            statement.setString(4, nationality);
            statement.executeUpdate();
        }
    }

    private static Map<String, String> personOf(Connection connection, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT nationality, local_national, gender, version::text AS version,
                       ai_inferred_fields::text AS fields, ai_inferred_by::text AS sources,
                       ai_nationality_reading::text AS reading
                FROM app_lm_person WHERE id = ?""")) {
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

    private static String mappingOf(Connection connection, UUID person) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT nationality FROM app_lm_project_candidate WHERE person_id = ?")) {
            statement.setObject(1, person);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getString(1);
            }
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
