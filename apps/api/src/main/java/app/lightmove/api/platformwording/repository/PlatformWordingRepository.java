package app.lightmove.api.platformwording.repository;

import app.lightmove.api.core.wording.model.WordingOverride;
import app.lightmove.api.platformwording.model.WordingChange;
import app.lightmove.api.platformwording.model.WordingDraft;
import app.lightmove.api.platformwording.model.WordingKeyChange;
import app.lightmove.api.platformwording.model.WordingRelease;
import app.lightmove.api.platformwording.model.WordingReleaseLine;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** The console's drafts, releases and live-label moves of the platform wording. No workspace. */
@Repository
@RequiredArgsConstructor
public class PlatformWordingRepository {

    private static final String LIVE = "live";

    private static final TypeReference<Map<String, WordingOverride>> OVERRIDES = new TypeReference<>() {
    };
    private static final TypeReference<List<WordingChange>> CHANGES = new TypeReference<>() {
    };

    private static final String DRAFT_COLUMNS = """
            SELECT d.key, d.text, d.shipped_sha256, d.note, d.updated_at, author.full_name AS updated_by
            FROM app_lm_platform_wording_draft d
            LEFT JOIN app_lm_user author ON author.id = d.updated_by
            """;

    private final JdbcClient jdbc;
    private final ObjectMapper json;

    /** Held to the end of the transaction: one publish or move at a time, each reading the live release it replaces. */
    public void lock() {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended('wording', 0))").query(row -> { });
    }

    public List<WordingDraft> drafts() {
        return jdbc.sql(DRAFT_COLUMNS + "ORDER BY d.updated_at, d.key").query(PlatformWordingRepository::draftOf).list();
    }

    /**
     * Locked to the end of the publish: a save of one of them waits, and lands as a new draft once these are gone,
     * rather than being deleted unpublished.
     */
    public List<WordingDraft> draftsLockedForPublish() {
        return jdbc.sql(DRAFT_COLUMNS + "ORDER BY d.updated_at, d.key FOR UPDATE OF d")
                .query(PlatformWordingRepository::draftOf)
                .list();
    }

    public Optional<WordingDraft> draftOf(String key) {
        return jdbc.sql(DRAFT_COLUMNS + "WHERE d.key = :key").param("key", key).query(PlatformWordingRepository::draftOf)
                .optional();
    }

    public void saveDraft(String key, String text, String shippedSha256, String note, UUID userId) {
        jdbc.sql("""
                        INSERT INTO app_lm_platform_wording_draft (key, text, shipped_sha256, note, updated_by)
                        VALUES (:key, :text, :sha, :note, :userId)
                        ON CONFLICT (key) DO UPDATE
                            SET text = EXCLUDED.text, shipped_sha256 = EXCLUDED.shipped_sha256, note = EXCLUDED.note,
                                updated_by = EXCLUDED.updated_by, updated_at = now()
                        """)
                .param("key", key)
                .param("text", text)
                .param("sha", shippedSha256)
                .param("note", note)
                .param("userId", userId)
                .update();
    }

    public boolean removeDraft(String key) {
        return jdbc.sql("DELETE FROM app_lm_platform_wording_draft WHERE key = :key").param("key", key).update() > 0;
    }

    public void removeDrafts(List<String> keys) {
        jdbc.sql("DELETE FROM app_lm_platform_wording_draft WHERE key IN (:keys)").param("keys", keys).update();
    }

    public int liveVersion() {
        return jdbc.sql("SELECT version FROM app_lm_platform_wording_label WHERE label = :label")
                .param("label", LIVE)
                .query(Integer.class)
                .single();
    }

    public Optional<WordingRelease> release(int version) {
        return jdbc.sql("""
                        SELECT r.version, r.overrides::text AS overrides, r.changes::text AS changes, r.note,
                               r.published_at, author.full_name AS published_by
                        FROM app_lm_platform_wording_release r
                        LEFT JOIN app_lm_user author ON author.id = r.published_by
                        WHERE r.version = :version
                        """)
                .param("version", version)
                .query((row, index) -> new WordingRelease(row.getInt("version"),
                        json.readValue(row.getString("overrides"), OVERRIDES),
                        json.readValue(row.getString("changes"), CHANGES), row.getString("note"),
                        row.getString("published_by"), instantOf(row, "published_at")))
                .optional();
    }

    public List<WordingReleaseLine> newestFirstReleases() {
        return jdbc.sql("""
                        SELECT r.version, r.note, jsonb_array_length(r.changes) AS change_count, r.published_at,
                               author.full_name AS published_by
                        FROM app_lm_platform_wording_release r
                        LEFT JOIN app_lm_user author ON author.id = r.published_by
                        ORDER BY r.version DESC
                        """)
                .query((row, index) -> new WordingReleaseLine(row.getInt("version"), row.getString("note"),
                        row.getInt("change_count"), row.getString("published_by"), instantOf(row, "published_at")))
                .list();
    }

    public int nextVersion() {
        return jdbc.sql("SELECT coalesce(max(version), 0) + 1 FROM app_lm_platform_wording_release")
                .query(Integer.class)
                .single();
    }

    public void insertRelease(int version, Map<String, WordingOverride> overrides, List<WordingChange> changes,
                              String note, UUID userId) {
        jdbc.sql("""
                        INSERT INTO app_lm_platform_wording_release (version, overrides, changes, note, published_by)
                        VALUES (:version, CAST(:overrides AS jsonb), CAST(:changes AS jsonb), :note, :userId)
                        """)
                .param("version", version)
                .param("overrides", json.writeValueAsString(overrides))
                .param("changes", json.writeValueAsString(changes))
                .param("note", note)
                .param("userId", userId)
                .update();
    }

    public void moveLive(int from, int to, UUID userId, String reason) {
        jdbc.sql("""
                        UPDATE app_lm_platform_wording_label SET version = :to, moved_by = :userId, moved_at = now()
                        WHERE label = :label
                        """)
                .param("to", to)
                .param("userId", userId)
                .param("label", LIVE)
                .update();
        jdbc.sql("""
                        INSERT INTO app_lm_platform_wording_label_move (label, from_version, to_version, reason, moved_by)
                        VALUES (:label, :from, :to, :reason, :userId)
                        """)
                .param("label", LIVE)
                .param("from", from)
                .param("to", to)
                .param("reason", reason)
                .param("userId", userId)
                .update();
    }

    public List<WordingKeyChange> newestFirstChangesOf(String key) {
        return changesOf(key, Integer.MAX_VALUE);
    }

    public Optional<WordingKeyChange> latestChangeOf(String key) {
        return changesOf(key, 1).stream().findFirst();
    }

    private List<WordingKeyChange> changesOf(String key, int limit) {
        return jdbc.sql("""
                        SELECT r.version, c ->> 'from' AS from_text, c ->> 'to' AS to_text, r.note, r.published_at,
                               author.full_name AS published_by
                        FROM app_lm_platform_wording_release r
                        CROSS JOIN LATERAL jsonb_array_elements(r.changes) c
                        LEFT JOIN app_lm_user author ON author.id = r.published_by
                        WHERE c ->> 'key' = :key
                        ORDER BY r.version DESC
                        LIMIT :limit
                        """)
                .param("key", key)
                .param("limit", limit)
                .query(PlatformWordingRepository::keyChangeOf)
                .list();
    }

    public Map<String, WordingKeyChange> latestChangeByKey() {
        Map<String, WordingKeyChange> latest = new HashMap<>();
        jdbc.sql("""
                        SELECT DISTINCT ON (c ->> 'key') c ->> 'key' AS key, r.version, c ->> 'from' AS from_text,
                               c ->> 'to' AS to_text, r.note, r.published_at, author.full_name AS published_by
                        FROM app_lm_platform_wording_release r
                        CROSS JOIN LATERAL jsonb_array_elements(r.changes) c
                        LEFT JOIN app_lm_user author ON author.id = r.published_by
                        ORDER BY c ->> 'key', r.version DESC
                        """)
                .query(row -> {
                    latest.put(row.getString("key"), keyChangeOf(row, 0));
                });
        return latest;
    }

    private static WordingDraft draftOf(ResultSet row, int index) throws SQLException {
        return new WordingDraft(row.getString("key"), row.getString("text"), row.getString("shipped_sha256"),
                row.getString("note"), row.getString("updated_by"), instantOf(row, "updated_at"));
    }

    private static WordingKeyChange keyChangeOf(ResultSet row, int index) throws SQLException {
        return new WordingKeyChange(row.getInt("version"), row.getString("from_text"), row.getString("to_text"),
                row.getString("note"), row.getString("published_by"), instantOf(row, "published_at"));
    }

    private static Instant instantOf(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column).toInstant();
    }
}
