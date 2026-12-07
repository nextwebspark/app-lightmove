package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The request a subject access export or an erasure answers: checked, written on the action's audit line so the log
 * doubles as the firm's record of requests, and the day the person last asked from their privacy page.
 */
@Component
@RequiredArgsConstructor
public class PersonDataRequests {

    /** A privacy-page request older than this is taken as answered: a month to reply, extendable by two (Art. 12(3)). */
    private static final Duration STILL_OPEN = Duration.ofDays(92);

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    /** A day ahead of UTC's is still today somewhere east of it. */
    public DataRequest of(@Nullable String reference, @Nullable LocalDate receivedOn) {
        LocalDate latestToday = clock.instant().atZone(ZoneOffset.UTC).toLocalDate().plusDays(1);
        if (receivedOn != null && receivedOn.isAfter(latestToday)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "requestReceivedOn",
                    "A request can't have arrived after today");
        }
        return new DataRequest(reference == null || reference.isBlank() ? null : reference.strip(), receivedOn);
    }

    public void describe(AuditService.Builder event, DataRequest request) {
        event.detailIfPresent("requestReference", request.reference())
                .detailIfPresent("requestReceivedOn",
                        request.receivedOn() == null ? null : request.receivedOn().toString());
    }

    public @Nullable LocalDate lastAskedOn(UUID workspaceId, UUID personId, PrivacyRequestKind kind) {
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
        return asked == null ? null : asked.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
    }
}
