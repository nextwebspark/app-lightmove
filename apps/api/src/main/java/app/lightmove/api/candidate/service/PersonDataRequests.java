package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.workspace.service.DateTimePreferenceService;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The request a subject access export or an erasure answers: checked, written on the action's audit line so the log
 * doubles as the firm's record of requests, and the day the person last asked from their privacy page. Days are the
 * acting admin's, in their own zone, so a letter is never dated before the request it answers.
 */
@Component
@RequiredArgsConstructor
public class PersonDataRequests {

    /** A privacy-page request older than this is taken as answered: a month to reply, extendable by two (Art. 12(3)). */
    private static final Duration STILL_OPEN = Duration.ofDays(92);
    private static final Pattern REFERENCE_SHAPE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._/#-]*");
    /** A name part this short ("Al", "Li") matches too many codes to be told from one. */
    private static final int SHORTEST_NAME_PART = 3;

    private final NamedParameterJdbcTemplate jdbc;
    private final DateTimePreferenceService dateTimePreferences;
    private final Clock clock;

    /** The audit log outlives the person, so a reference holding any part of their name is refused, joined or not. */
    public DataRequest of(UUID workspaceId, UUID userId, @Nullable String reference, @Nullable LocalDate receivedOn,
                          String personName) {
        if (receivedOn != null && receivedOn.isAfter(todayOf(workspaceId, userId))) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "requestReceivedOn",
                    "A request can't have arrived after today");
        }
        String stripped = reference == null || reference.isBlank() ? null : reference.strip();
        if (stripped != null && (stripped.length() > DataRequest.MAX_REFERENCE
                || !REFERENCE_SHAPE.matcher(stripped).matches())) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "requestReference",
                    "Use up to 40 letters, numbers and . _ / # -");
        }
        if (stripped != null && namesThem(stripped, personName)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "requestReference",
                    "Use your own reference, never their name");
        }
        return new DataRequest(stripped, receivedOn);
    }

    public void describe(AuditService.Builder event, DataRequest request) {
        event.detailIfPresent("requestReference", request.reference())
                .detailIfPresent("requestReceivedOn",
                        request.receivedOn() == null ? null : request.receivedOn().toString());
    }

    public @Nullable LocalDate lastAskedOn(UUID workspaceId, UUID userId, UUID personId, PrivacyRequestKind kind) {
        Timestamp asked = jdbc.queryForObject("""
                SELECT max(a.occurred_at) FROM app_lm_person_activity a
                JOIN app_lm_person p ON p.id = a.person_id
                WHERE a.person_id = :personId AND p.workspace_id = :workspaceId AND a.kind = :activityKind
                  AND a.details ->> 'kind' = :kind AND a.occurred_at >= :since
                """, new MapSqlParameterSource("personId", personId)
                .addValue("workspaceId", workspaceId)
                .addValue("activityKind", PersonActivityKind.PRIVACY_REQUEST_RECEIVED.name())
                .addValue("kind", kind.value())
                .addValue("since", Timestamp.from(clock.instant().minus(STILL_OPEN))), Timestamp.class);
        return asked == null ? null : asked.toInstant().atZone(zoneOf(workspaceId, userId)).toLocalDate();
    }

    public LocalDate todayOf(UUID workspaceId, UUID userId) {
        return clock.instant().atZone(zoneOf(workspaceId, userId)).toLocalDate();
    }

    private ZoneId zoneOf(UUID workspaceId, UUID userId) {
        return dateTimePreferences.zoneOf(workspaceId, userId);
    }

    static boolean namesThem(String reference, String personName) {
        String letters = folded(reference).replaceAll("[^a-z]", "");
        return Arrays.stream(folded(personName).split("[^a-z]+"))
                .filter(part -> part.length() >= SHORTEST_NAME_PART)
                .anyMatch(letters::contains);
    }

    private static String folded(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
