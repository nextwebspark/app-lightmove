package app.lightmove.api.publicapi.service;

import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.tenant.WorkspaceScope;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.NamedInterface;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * A create asked twice with one {@code Idempotency-Key} runs once (V253): the first claims the key, runs, and stores
 * its answer; a retry with the same request is answered from the store; the same key with a different request is
 * refused ({@code IDEMPOTENCY_KEY_REUSED}), and one while the first still runs is told to wait
 * ({@code IDEMPOTENCY_IN_PROGRESS}). A first request that fails gives its key back, so the retry runs. Keys are per
 * credential and last 24 hours.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@NamedInterface(name = "api", propagate = false)
public class PublicIdempotency {

    static final Duration LIFETIME = Duration.ofHours(24);
    /** Far past any create's request timeout: a claim older than this belongs to a request that died with its instance. */
    static final Duration CLAIM_LEASE = Duration.ofMinutes(5);
    private static final Pattern KEY = Pattern.compile("[\\x21-\\x7E]{1,255}");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;

    /** The stored or fresh answer, and whether it was replayed from the store. */
    @NamedInterface(name = "api", propagate = false)
    public record Answer(int status, JsonNode body, boolean replayed) {}

    /**
     * Runs {@code create} once for this credential and key. With no key it simply runs. {@code request} is what
     * makes two requests the same: the route and the body, serialised.
     */
    public Answer once(UUID workspaceId, UUID credentialId, @Nullable String idempotencyKey, String route,
                       Object request, int createdStatus, Supplier<Object> create) {
        if (idempotencyKey == null) {
            return new Answer(createdStatus, json.valueToTree(create.get()), false);
        }
        if (!KEY.matcher(idempotencyKey).matches()) {
            throw ApiException.of(ErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
        String fingerprint = fingerprintOf(route, request);
        return WorkspaceScope.call(workspaceId, () -> {
            if (!claim(workspaceId, credentialId, idempotencyKey, fingerprint)) {
                return held(credentialId, idempotencyKey, fingerprint);
            }
            JsonNode body;
            try {
                body = json.valueToTree(create.get());
            } catch (RuntimeException failed) {
                release(credentialId, idempotencyKey);
                throw failed;
            }
            jdbc.update("""
                    UPDATE app_lm_idempotency_record SET status = 'DONE', response_status = ?, response_body = ?::jsonb
                    WHERE credential_id = ? AND idempotency_key = ?""",
                    createdStatus, json.writeValueAsString(body), credentialId, idempotencyKey);
            return new Answer(createdStatus, body, false);
        });
    }

    /** Hourly, across every workspace: rows past their 24 hours. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public void purgeExpired() {
        Integer purged = jdbc.queryForObject("SELECT app_lm_purge_expired_idempotency_records(?)", Integer.class,
                Timestamp.from(clock.instant()));
        if (purged != null && purged > 0) {
            log.info("Purged {} expired idempotency records", purged);
        }
    }

    /**
     * True when this request now holds the key. An expired record is cleared first, as though it were gone, and so is
     * a claim whose request never finished: an instance that died mid-create would otherwise answer every retry
     * IDEMPOTENCY_IN_PROGRESS for a day.
     */
    private boolean claim(UUID workspaceId, UUID credentialId, String key, String fingerprint) {
        Instant now = clock.instant();
        jdbc.update("DELETE FROM app_lm_idempotency_record WHERE credential_id = ? AND idempotency_key = ? "
                + "AND (expires_at <= ? OR (status = 'IN_PROGRESS' AND created_at <= ?))", credentialId, key,
                Timestamp.from(now), Timestamp.from(now.minus(CLAIM_LEASE)));
        return jdbc.update("""
                INSERT INTO app_lm_idempotency_record
                    (workspace_id, credential_id, idempotency_key, fingerprint, status, created_at, expires_at)
                VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?, ?)
                ON CONFLICT (credential_id, idempotency_key) DO NOTHING""",
                workspaceId, credentialId, key, fingerprint, Timestamp.from(now), Timestamp.from(now.plus(LIFETIME))) == 1;
    }

    private Answer held(UUID credentialId, String key, String fingerprint) {
        List<Answer> stored = jdbc.query("""
                SELECT fingerprint, status, response_status, response_body::text AS body
                FROM app_lm_idempotency_record WHERE credential_id = ? AND idempotency_key = ?""",
                (row, index) -> {
                    if (!row.getString("fingerprint").equals(fingerprint)) {
                        throw ApiException.of(ErrorCode.IDEMPOTENCY_KEY_REUSED);
                    }
                    if (!"DONE".equals(row.getString("status"))) {
                        throw ApiException.of(ErrorCode.IDEMPOTENCY_IN_PROGRESS);
                    }
                    return new Answer(row.getInt("response_status"), json.readTree(row.getString("body")), true);
                }, credentialId, key);
        if (stored.isEmpty()) {
            // Released between our claim and this read: the first request failed, so this one may be retried.
            throw ApiException.of(ErrorCode.IDEMPOTENCY_IN_PROGRESS);
        }
        return stored.getFirst();
    }

    private void release(UUID credentialId, String key) {
        jdbc.update("DELETE FROM app_lm_idempotency_record WHERE credential_id = ? AND idempotency_key = ?",
                credentialId, key);
    }

    private String fingerprintOf(String route, Object request) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(route.getBytes(StandardCharsets.UTF_8));
            sha.update((byte) 0);
            sha.update(json.writeValueAsBytes(request));
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
