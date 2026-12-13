package app.lightmove.api.candidate;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** V284 names every existing firm: its workspace's name and its first admin, never over what an admin saved. */
class CandidatePrivacyFirmDefaultsMigrationTest {

    private static final UUID FIRST_ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID LATER_ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID EARLY_MEMBER = UUID.fromString("00000000-0000-0000-0000-0000000000a3");
    private static final UUID LEFT_ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a4");

    private static final UUID UNSET = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID NAME_SAVED = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final UUID ALL_SAVED = UUID.fromString("00000000-0000-0000-0000-0000000000b3");
    private static final UUID DELETED = UUID.fromString("00000000-0000-0000-0000-0000000000b4");

    @Test
    @DisplayName("V284 fills a blank legal name and privacy contact from the workspace and its first active admin")
    void fillsOnlyWhatIsBlank() throws Exception {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))) {
            postgres.start();
            migrateTo(postgres, "283");
            try (Connection connection = connect(postgres)) {
                for (UUID user : new UUID[] {FIRST_ADMIN, LATER_ADMIN, EARLY_MEMBER, LEFT_ADMIN}) {
                    user(connection, user);
                }
                workspace(connection, UNSET, "Meridian Search", "ACTIVE");
                member(connection, UNSET, EARLY_MEMBER, "ACTIVE", "2026-01-01T00:00:00Z", "MEMBER");
                member(connection, UNSET, LEFT_ADMIN, "REMOVED", "2026-01-02T00:00:00Z", "ADMIN");
                member(connection, UNSET, FIRST_ADMIN, "ACTIVE", "2026-01-03T00:00:00Z", "ADMIN");
                member(connection, UNSET, LATER_ADMIN, "ACTIVE", "2026-01-04T00:00:00Z", "ADMIN");

                workspace(connection, NAME_SAVED, "Gulf Talent", "ACTIVE");
                member(connection, NAME_SAVED, LATER_ADMIN, "ACTIVE", "2026-01-01T00:00:00Z", "ADMIN");
                privacy(connection, NAME_SAVED, "Gulf Talent Partners FZ-LLC", null);

                workspace(connection, ALL_SAVED, "Harbour Search", "ACTIVE");
                member(connection, ALL_SAVED, FIRST_ADMIN, "ACTIVE", "2026-01-01T00:00:00Z", "ADMIN");
                privacy(connection, ALL_SAVED, "Harbour Search Ltd", "privacy@harbour.example");

                workspace(connection, DELETED, "Gone Search", "DELETED");
                member(connection, DELETED, FIRST_ADMIN, "ACTIVE", "2026-01-01T00:00:00Z", "ADMIN");
            }

            migrateTo(postgres, "284");

            try (Connection connection = connect(postgres)) {
                assertThat(privacyOf(connection, UNSET))
                        .containsExactly("Meridian Search", FIRST_ADMIN + "@example.com");
                assertThat(privacyOf(connection, NAME_SAVED))
                        .containsExactly("Gulf Talent Partners FZ-LLC", LATER_ADMIN + "@example.com");
                assertThat(privacyOf(connection, ALL_SAVED))
                        .containsExactly("Harbour Search Ltd", "privacy@harbour.example");
                assertThat(privacyOf(connection, DELETED)).isNull();
            }
        }
    }

    private static void user(Connection connection, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_user (id, email, full_name) VALUES (?, ?, 'Seed User')""")) {
            statement.setObject(1, id);
            statement.setString(2, id + "@example.com");
            statement.execute();
        }
    }

    private static void workspace(Connection connection, UUID id, String name, String status) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_workspace (id, name, slug, email_domain, created_by, mode, status, deleted_at,
                                              purge_after)
                VALUES (?, ?, ?, 'example.com', ?, 'AGENCY', ?,
                        CASE WHEN ? = 'DELETED' THEN now() END, CASE WHEN ? = 'DELETED' THEN now() + interval '30 days' END)""")) {
            statement.setObject(1, id);
            statement.setString(2, name);
            statement.setString(3, id.toString());
            statement.setObject(4, FIRST_ADMIN);
            statement.setString(5, status);
            statement.setString(6, status);
            statement.setString(7, status);
            statement.execute();
        }
    }

    private static void member(Connection connection, UUID workspaceId, UUID userId, String status, String joinedAt,
                               String role) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                WITH joined AS (
                    INSERT INTO app_lm_workspace_member (id, workspace_id, user_id, status, joined_at)
                    VALUES (gen_random_uuid(), ?, ?, ?, ?::timestamptz)
                    RETURNING id)
                INSERT INTO app_lm_workspace_member_role (member_id, role_id)
                SELECT joined.id, r.id FROM joined, app_lm_role r WHERE r.scope = 'WORKSPACE' AND r.name = ?""")) {
            statement.setObject(1, workspaceId);
            statement.setObject(2, userId);
            statement.setString(3, status);
            statement.setString(4, joinedAt);
            statement.setString(5, role);
            statement.execute();
        }
    }

    private static void privacy(Connection connection, UUID workspaceId, String name, String contact)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, controller_name, privacy_contact_email)
                VALUES (?, ?, ?)""")) {
            statement.setObject(1, workspaceId);
            statement.setString(2, name);
            statement.setString(3, contact);
            statement.execute();
        }
    }

    private static String[] privacyOf(Connection connection, UUID workspaceId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT controller_name, privacy_contact_email FROM app_lm_workspace_candidate_privacy
                WHERE workspace_id = ?""")) {
            statement.setObject(1, workspaceId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? new String[] {rows.getString(1), rows.getString(2)} : null;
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
