package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * V286 moves every firm to legitimate interests without changing what anyone was told, keeps a UAE firm tracking
 * consent, and gives a firm's own link that no version names a version.
 */
class SimpleCandidatePrivacyMigrationTest {

    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID CONTRACT_FIRM = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID MOVED_LINK_FIRM = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final UUID VERSIONED_FIRM = UUID.fromString("00000000-0000-0000-0000-0000000000b3");

    @Test
    @DisplayName("V286 keeps each person's basis, keeps UAE firms tracking consent and versions every unversioned own link")
    void movesTheDefaultWithoutChangingWhatAnyoneWasTold() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))) {
            postgres.start();
            migrateTo(postgres, "285");
            UUID toldTheDefault;
            UUID choseConsent;
            UUID onLegitimateInterests;
            try (Connection connection = connect(postgres)) {
                execute(connection, "INSERT INTO app_lm_user (id, email, full_name) VALUES (?, 'admin@example.com', 'Admin')",
                        ADMIN);
                for (UUID workspace : new UUID[] {CONTRACT_FIRM, MOVED_LINK_FIRM, VERSIONED_FIRM}) {
                    execute(connection, """
                            INSERT INTO app_lm_workspace (id, name, slug, email_domain, created_by, mode, status)
                            VALUES (?, 'Firm', ?::text, 'example.com', ?, 'AGENCY', 'ACTIVE')""",
                            workspace, workspace, ADMIN);
                }
                privacy(connection, CONTRACT_FIRM, "CONTRACT", "UAE", "https://contract.example/privacy");
                privacy(connection, MOVED_LINK_FIRM, "LEGITIMATE_INTEREST", null, "https://moved.example/v2");
                privacy(connection, VERSIONED_FIRM, "LEGITIMATE_INTEREST", "EU", "https://versioned.example/privacy");
                version(connection, MOVED_LINK_FIRM, "v1", "https://moved.example/v1");
                version(connection, VERSIONED_FIRM, "first", "https://versioned.example/privacy");

                toldTheDefault = person(connection, CONTRACT_FIRM, null);
                choseConsent = person(connection, CONTRACT_FIRM, "CONSENT");
                onLegitimateInterests = person(connection, MOVED_LINK_FIRM, null);
            }

            migrateTo(postgres, "286");

            try (Connection connection = connect(postgres)) {
                assertThat(text(connection, "SELECT default_lawful_basis || ' ' || track_consent"
                        + " FROM app_lm_workspace_candidate_privacy WHERE workspace_id = ?", CONTRACT_FIRM))
                        .containsExactly("LEGITIMATE_INTEREST true");
                assertThat(text(connection, "SELECT lawful_basis FROM app_lm_person WHERE id = ?", toldTheDefault))
                        .containsExactly("CONTRACT");
                assertThat(text(connection, "SELECT lawful_basis FROM app_lm_person WHERE id = ?", choseConsent))
                        .containsExactly("CONSENT");
                assertThat(text(connection, "SELECT coalesce(lawful_basis, 'none') FROM app_lm_person WHERE id = ?",
                        onLegitimateInterests)).containsExactly("none");

                assertThat(text(connection, NOTICE_URLS, CONTRACT_FIRM)).containsExactly("https://contract.example/privacy");
                assertThat(text(connection, NOTICE_URLS, MOVED_LINK_FIRM))
                        .containsExactly("https://moved.example/v2", "https://moved.example/v1");
                assertThat(text(connection, NOTICE_URLS, VERSIONED_FIRM))
                        .containsExactly("https://versioned.example/privacy");

                assertThat(text(connection, "SELECT jurisdiction FROM app_lm_workspace_candidate_privacy"
                        + " WHERE workspace_id = ?", CONTRACT_FIRM)).as("kept until no revision reads it")
                        .containsExactly("UAE");
            }
        }
    }

    private static final String NOTICE_URLS = """
            SELECT notice_url FROM app_lm_workspace_privacy_notice_version WHERE workspace_id = ?
            ORDER BY published_at DESC, id DESC""";

    private static void privacy(Connection connection, UUID workspaceId, String basis, String jurisdiction,
                                String noticeUrl) throws SQLException {
        execute(connection, """
                INSERT INTO app_lm_workspace_candidate_privacy
                    (workspace_id, controller_name, privacy_contact_email, notice_url, default_lawful_basis,
                     jurisdiction, updated_by)
                VALUES (?, 'Firm Ltd', 'privacy@firm.example', ?, ?, ?, ?)""",
                workspaceId, noticeUrl, basis, jurisdiction, ADMIN);
    }

    private static void version(Connection connection, UUID workspaceId, String version, String noticeUrl)
            throws SQLException {
        execute(connection, """
                INSERT INTO app_lm_workspace_privacy_notice_version (workspace_id, version, notice_url, published_at)
                VALUES (?, ?, ?, now() - interval '1 day')""", workspaceId, version, noticeUrl);
    }

    private static UUID person(Connection connection, UUID workspaceId, String basis) throws SQLException {
        UUID id = UUID.randomUUID();
        execute(connection, """
                INSERT INTO app_lm_person (id, workspace_id, full_name, source, created_by, lawful_basis, lawful_basis_set_at)
                VALUES (?, ?, 'Person', 'MANUAL', ?, ?::varchar, CASE WHEN ?::varchar IS NULL THEN NULL ELSE now() END)""",
                id, workspaceId, ADMIN, basis, basis);
        return id;
    }

    private static void execute(Connection connection, String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            statement.execute();
        }
    }

    private static List<String> text(Connection connection, String sql, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                List<String> values = new ArrayList<>();
                while (rows.next()) {
                    values.add(rows.getString(1));
                }
                return values;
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
