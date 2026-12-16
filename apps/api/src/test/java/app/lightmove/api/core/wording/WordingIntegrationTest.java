package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.FixtureJdbc;
import app.lightmove.api.IntegrationTest;
import app.lightmove.api.core.reload.PlatformConfigReload;
import app.lightmove.api.core.wording.service.Wording;
import java.time.Duration;
import java.util.Map;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** What a text serves as, and how a release published on one instance reaches another. */
@IntegrationTest
// So a reload seen without recheck() can only have come through the notification.
@TestPropertySource(properties = "lightmove.platform.config-reload-check=PT1H")
class WordingIntegrationTest {

    private static final String TOAST = "test.positions.archivedToast";
    private static final String SHIPPED = "{name} archived. It stays in Reports.";

    @Autowired Wording wording;
    @Autowired JdbcClient jdbc;
    @Autowired PlatformConfigReload reload;
    @Autowired TransactionTemplate transactions;
    @Autowired @FixtureJdbc JdbcTemplate db;

    @BeforeEach
    @AfterEach
    void serveTheShippedWordingAgain() {
        db.execute("ALTER TABLE IF EXISTS app_lm_platform_wording_release_away RENAME TO app_lm_platform_wording_release");
        WordingFixtures.serveShippedWording(db);
        wording.reload();
    }

    @Test
    @DisplayName("with nothing published a text serves as shipped, its placeholders filled")
    void nothingPublishedServesTheShippedText() {
        assertThat(wording.text(TOAST)).isEqualTo(SHIPPED);
        assertThat(wording.text(TOAST, Map.of("name", "VP Finance")))
                .isEqualTo("VP Finance archived. It stays in Reports.");
        assertThat(wording.served().version()).isEqualTo(1);
    }

    @Test
    @DisplayName("a release serves on an instance the notification reached, with no timed check")
    void aReleaseServesOnceTheNotificationArrives() {
        wording.text(TOAST);
        int version = nextRelease();

        transactions.executeWithoutResult(status -> {
            jdbc.sql("UPDATE app_lm_platform_wording_label SET version = :version").param("version", version).update();
            reload.bump(Wording.SCOPE);
        });

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(wording.text(TOAST)).isEqualTo("{name} is archived."));
    }

    @Test
    @DisplayName("with the release unreadable the shipped text serves, and the caller's transaction stays usable")
    void anUnreadableReleaseServesTheShippedText() {
        int version = nextRelease();
        db.update("UPDATE app_lm_platform_wording_label SET version = ?", version);
        wording.reload();
        assertThat(wording.text(TOAST)).isEqualTo("{name} is archived.");

        db.execute("ALTER TABLE app_lm_platform_wording_release RENAME TO app_lm_platform_wording_release_away");
        wording.reload();

        Integer answeredAfterTheRead = transactions.execute(status -> {
            assertThat(wording.text(TOAST)).isEqualTo(SHIPPED);
            return jdbc.sql("SELECT 1").query(Integer.class).single();
        });
        assertThat(answeredAfterTheRead).isEqualTo(1);
    }

    /** Written past the application, as a publish would leave it. */
    private int nextRelease() {
        Integer version = db.queryForObject(
                "SELECT coalesce(max(version), 0) + 1 FROM app_lm_platform_wording_release", Integer.class);
        db.update("""
                INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
                VALUES (?, jsonb_build_object(?::text, jsonb_build_object('text', '{name} is archived.',
                        'shippedSha256', 'any')), '[]'::jsonb, 'Shorter')
                """, version, TOAST);
        return version;
    }
}
