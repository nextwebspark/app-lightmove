package app.lightmove.api.core.wording;

import org.springframework.jdbc.core.JdbcTemplate;

/** Puts the wording back as a fresh database has it: release 1, the shipped text, live, and no drafts. */
public final class WordingFixtures {

    private WordingFixtures() {
    }

    public static void serveShippedWording(JdbcTemplate db) {
        // TRUNCATE, because the append-only trigger refuses a DELETE even from the fixture's superuser.
        db.execute("""
                TRUNCATE app_lm_platform_wording_draft, app_lm_platform_wording_label_move,
                         app_lm_platform_wording_label, app_lm_platform_wording_release
                """);
        db.update("""
                INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note)
                VALUES (1, '{}'::jsonb, '[]'::jsonb, 'The wording every screen, email and report shipped with')
                """);
        db.update("INSERT INTO app_lm_platform_wording_label (label, version) VALUES ('live', 1)");
    }
}
