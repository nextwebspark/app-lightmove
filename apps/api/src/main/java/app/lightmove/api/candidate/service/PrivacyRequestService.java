package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyRequestAnswer;
import app.lightmove.api.candidate.constant.PrivacyRequestKind;
import app.lightmove.api.candidate.constant.PrivacyRequestSource;
import app.lightmove.api.candidate.constant.RequestedRight;
import app.lightmove.api.candidate.dto.LogPrivacyRequestRequest;
import app.lightmove.api.candidate.dto.PrivacyRequestResponse;
import app.lightmove.api.candidate.dto.PrivacyRequestsResponse;
import app.lightmove.api.candidate.model.DataRequest;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.workspace.service.DateTimePreferenceService;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What people asked the firm to do with their data, each due one month after it arrived (Art. 12(3)): taken from the
 * privacy page, logged by an admin, and answered by an export, an erasure or an admin marking it. Days are the
 * workspace's, so a request is never dated after the day its admins saw it arrive.
 */
@Service
@RequiredArgsConstructor
public class PrivacyRequestService {

    private static final String PERSON_TARGET = "person";

    private final NamedParameterJdbcTemplate jdbc;
    private final PersonDataRequests dataRequests;
    private final DateTimePreferenceService dateTimePreferences;
    private final AuditService audit;
    private final Clock clock;

    /** Inside the privacy page's own transaction; a request already open for the same thing adds nothing. */
    public void receivedFromPage(UUID workspaceId, UUID personId, PrivacyRequestKind kind) {
        RequestedRight right = switch (kind) {
            case COPY -> RequestedRight.COPY;
            case DELETION -> RequestedRight.DELETION;
            case OBJECTION -> throw new IllegalArgumentException("An objection is acted on at once, never waits");
        };
        insert(workspaceId, personId, right, PrivacyRequestSource.PRIVACY_PAGE, null, todayOf(workspaceId), null);
    }

    @Transactional(readOnly = true)
    public PrivacyRequestsResponse open(UUID workspaceId) {
        List<PrivacyRequestResponse> requests = jdbc.query("""
                SELECT r.id, r.person_id, p.full_name, r.requested_right, r.source, u.full_name AS logged_by_name,
                       r.reference, r.received_on, r.due_on
                FROM app_lm_privacy_request r
                LEFT JOIN app_lm_person p ON p.id = r.person_id
                LEFT JOIN app_lm_user u ON u.id = r.logged_by
                WHERE r.workspace_id = :workspaceId AND r.answered_at IS NULL
                ORDER BY r.due_on, r.received_on, r.id
                """, new MapSqlParameterSource("workspaceId", workspaceId), (row, index) -> new PrivacyRequestResponse(
                row.getObject("id", UUID.class), row.getObject("person_id", UUID.class), row.getString("full_name"),
                RequestedRight.valueOf(row.getString("requested_right")).value(),
                PrivacyRequestSource.valueOf(row.getString("source")).value(), row.getString("logged_by_name"),
                row.getString("reference"), row.getObject("received_on", LocalDate.class),
                row.getObject("due_on", LocalDate.class)));
        return new PrivacyRequestsResponse(requests, todayOf(workspaceId));
    }

    @Transactional
    public PrivacyRequestResponse log(UUID workspaceId, UUID userId, LogPrivacyRequestRequest request,
                                      HttpServletRequest httpRequest) {
        RequestedRight right = ApiValueEnum.require(RequestedRight.class, request.right(), "request");
        String personName = jdbc.query("""
                SELECT full_name FROM app_lm_person WHERE id = :personId AND workspace_id = :workspaceId
                """, new MapSqlParameterSource("personId", request.personId()).addValue("workspaceId", workspaceId),
                rows -> rows.next() ? rows.getString("full_name") : null);
        if (personName == null) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        DataRequest checked = dataRequests.of(workspaceId, userId, request.reference(), request.receivedOn(),
                personName);
        UUID id = insert(workspaceId, request.personId(), right, PrivacyRequestSource.LOGGED, checked.reference(),
                request.receivedOn(), userId);
        if (id == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "right",
                    "They already have an open request for this");
        }
        AuditService.Builder event = audit.event(ProjectEventType.PERSON_PRIVACY_REQUEST_LOGGED)
                .actor(userId).workspace(workspaceId).target(PERSON_TARGET, request.personId()).from(httpRequest)
                .detail("right", right.value());
        dataRequests.describe(event, checked);
        event.record();
        return open(workspaceId).requests().stream().filter(open -> open.id().equals(id)).findFirst()
                .orElseThrow();
    }

    @Transactional
    public void markAnswered(UUID workspaceId, UUID userId, UUID requestId, HttpServletRequest httpRequest) {
        List<AnsweredRow> answered = answer("id = :requestId", new MapSqlParameterSource("requestId", requestId),
                workspaceId, userId, PrivacyRequestAnswer.MARKED);
        if (answered.isEmpty()) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        AnsweredRow row = answered.getFirst();
        audit.event(ProjectEventType.PERSON_PRIVACY_REQUEST_ANSWERED)
                .actor(userId).workspace(workspaceId).target(PERSON_TARGET, row.personId()).from(httpRequest)
                .detail("right", row.right().value())
                .detail("receivedOn", row.receivedOn().toString())
                .record();
    }

    /** An export of the person answers their open request for a copy; the export's own audit line is the record. */
    @Transactional
    public void answeredByExport(UUID workspaceId, UUID userId, UUID personId) {
        answer("person_id = :personId AND requested_right = 'COPY'", new MapSqlParameterSource("personId", personId),
                workspaceId, userId, PrivacyRequestAnswer.EXPORTED);
    }

    /** Inside the erasure's transaction, before the person's row goes: nothing of theirs is left to answer. */
    public void answeredByErasure(UUID workspaceId, @Nullable UUID userId, UUID personId) {
        answer("person_id = :personId", new MapSqlParameterSource("personId", personId), workspaceId, userId,
                PrivacyRequestAnswer.ERASED);
    }

    private @Nullable UUID insert(UUID workspaceId, UUID personId, RequestedRight right, PrivacyRequestSource source,
                                  @Nullable String reference, LocalDate receivedOn, @Nullable UUID loggedBy) {
        return jdbc.query("""
                INSERT INTO app_lm_privacy_request (workspace_id, person_id, requested_right, source, reference,
                                                    received_on, due_on, logged_by)
                VALUES (:workspaceId, :personId, :right, :source, :reference, :receivedOn, :dueOn, :loggedBy)
                ON CONFLICT (person_id, requested_right) WHERE answered_at IS NULL DO NOTHING
                RETURNING id
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("personId", personId)
                .addValue("right", right.name())
                .addValue("source", source.name())
                .addValue("reference", reference)
                .addValue("receivedOn", Date.valueOf(receivedOn))
                .addValue("dueOn", Date.valueOf(dueOf(receivedOn)))
                .addValue("loggedBy", loggedBy), rows -> rows.next() ? rows.getObject("id", UUID.class) : null);
    }

    private List<AnsweredRow> answer(String which, MapSqlParameterSource parameters, UUID workspaceId,
                                     @Nullable UUID userId, PrivacyRequestAnswer how) {
        String update = "UPDATE app_lm_privacy_request SET answered_at = :now, answered_by = :userId, answered_how = :how"
                + " WHERE workspace_id = :workspaceId AND answered_at IS NULL AND " + which
                + " RETURNING person_id, requested_right, received_on";
        return jdbc.query(update, parameters.addValue("workspaceId", workspaceId)
                .addValue("userId", userId)
                .addValue("how", how.name())
                .addValue("now", Timestamp.from(clock.instant())), (row, index) -> new AnsweredRow(
                row.getObject("person_id", UUID.class), RequestedRight.valueOf(row.getString("requested_right")),
                row.getObject("received_on", LocalDate.class)));
    }

    /** One calendar month, as Art. 12(3) counts it: the 31 January's answer is due on the 28 or 29 February. */
    static LocalDate dueOf(LocalDate receivedOn) {
        return receivedOn.plusMonths(1);
    }

    private LocalDate todayOf(UUID workspaceId) {
        return clock.instant().atZone(dateTimePreferences.workspaceDefaultsOf(workspaceId).zone()).toLocalDate();
    }

    private record AnsweredRow(@Nullable UUID personId, RequestedRight right, LocalDate receivedOn) {}
}
