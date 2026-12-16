package app.lightmove.api.retention.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import app.lightmove.api.candidate.model.ConsentClocks;
import app.lightmove.api.candidate.service.CandidatePrivacySettingsService;
import app.lightmove.api.candidate.service.PersonErasureService;
import app.lightmove.api.core.audit.constant.ProjectEventType;
import app.lightmove.api.core.audit.constant.WorkspaceEventType;
import app.lightmove.api.core.audit.service.AuditService;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.RetentionSettings;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.retention.dto.CandidateRetentionResponse;
import app.lightmove.api.retention.dto.NeverContactedDueResponse;
import app.lightmove.api.retention.dto.NeverContactedEraseResponse;
import app.lightmove.api.retention.dto.RetentionDuePersonResponse;
import app.lightmove.api.retention.dto.RetentionDueResponse;
import app.lightmove.api.retention.dto.RetentionEraseResponse;
import app.lightmove.api.retention.dto.RetentionKeepResponse;
import app.lightmove.api.retention.model.CandidateRetentionChoice;
import app.lightmove.api.retention.model.NeverContactedDue;
import app.lightmove.api.retention.model.NeverContactedErased;
import app.lightmove.api.workspace.model.Workspace;
import app.lightmove.api.workspace.service.WorkspaceLookup;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Candidate retention (#921): never deletes on its own; an admin deletes each due person through
 * {@link PersonErasureService} or keeps them. Due: last touch older than the period, no live position, no restriction.
 * Reads run in the workspace scope; without one, row-level security shows nobody due.
 */
@Service
@NamedInterface(name = "api", propagate = false)
public class CandidateRetentionService {

    private static final String KEPT_KIND = "RETENTION_KEPT";
    /** Asking for consent is not a touch: a request nobody answers must not keep someone past their period. */
    private static final List<String> CONSENT_KINDS = PersonActivityKind.consentKinds();
    public static final int MAX_PAGE = 500;

    /**
     * Over {@code p}, the person, bound to {@code :workspaceId}, {@code :cutoff}, {@code :now} and
     * {@code :consentKinds}. A migrated person's period runs from their import, not their source's creation date (F5).
     * Each touch is its own range test rather than one {@code greatest(…)}, so the latest line is an index probe and
     * only the due are read further.
     */
    private static final String DUE_WHERE = """
            WHERE p.workspace_id = :workspaceId
              AND NOT p.processing_restricted
              AND p.created_at < :cutoff
              AND NOT EXISTS (
                  SELECT 1 FROM app_lm_migration_record r
                  WHERE r.person_id = p.id AND r.target_entity = 'PERSON' AND r.imported_at >= :cutoff)
              AND (p.retention_kept_at IS NULL OR p.retention_kept_at < :cutoff)
              AND NOT EXISTS (
                  SELECT 1 FROM app_lm_person_activity a WHERE a.person_id = p.id AND a.occurred_at >= :cutoff
                     AND a.kind NOT IN (:consentKinds))
              AND NOT EXISTS (
                  SELECT 1 FROM app_lm_person_consent k WHERE k.person_id = p.id AND k.purpose = 'KEEP_ON_FILE'
                     AND k.status = 'GIVEN' AND k.valid_until > :now)
              AND (NOT :consentClocks OR NOT EXISTS (
                  SELECT 1 FROM app_lm_person_consent k WHERE k.person_id = p.id AND k.purpose = 'MANDATE'
                     AND k.status = 'GIVEN' AND (k.valid_until IS NULL OR k.valid_until > :now)))
              AND (NOT :consentClocks OR NOT EXISTS (
                  SELECT 1 FROM app_lm_person_consent k WHERE k.person_id = p.id AND k.requested_at > :askedCutoff
                     AND k.status IN ('REQUESTED', 'EXPIRED')
                     AND (k.answered_at IS NULL OR k.answered_at < k.requested_at)))
              AND NOT EXISTS (
                  SELECT 1 FROM app_lm_project_candidate c JOIN app_lm_project pr ON pr.id = c.project_id
                  WHERE c.person_id = p.id AND pr.archived_at IS NULL)
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final PersonErasureService erasure;
    private final AuditService audit;
    private final Clock clock;
    private final RetentionSettings settings;
    private final Optional<NeverContactedErasure> neverContacted;
    private final CandidatePrivacySettingsService privacy;
    private final WorkspaceLookup workspaces;
    private final boolean dataProtection;

    public CandidateRetentionService(NamedParameterJdbcTemplate jdbc, PersonErasureService erasure,
                                     AuditService audit, Clock clock, LightMoveProperties properties,
                                     Optional<NeverContactedErasure> neverContacted,
                                     CandidatePrivacySettingsService privacy, WorkspaceLookup workspaces) {
        this.jdbc = jdbc;
        this.erasure = erasure;
        this.audit = audit;
        this.clock = clock;
        this.settings = properties.retention();
        this.neverContacted = neverContacted;
        this.privacy = privacy;
        this.workspaces = workspaces;
        this.dataProtection = properties.dataProtection().enabled();
    }

    @Transactional(readOnly = true)
    public CandidateRetentionResponse period(UUID workspaceId) {
        Optional<ChosenPeriod> chosen = chosenPeriodOf(workspaceId);
        // Not Optional.map: a chosen "never" is a null period, which map would read as no choice at all.
        Integer months = chosen.isPresent() ? chosen.get().months() : settings.candidateMonths();
        return new CandidateRetentionResponse(months, chosen.isPresent(), settings.candidateMonths(),
                RetentionSettings.CANDIDATE_MONTHS, neverContacted.map(NeverContactedErasure::months).orElse(null),
                requireWorkspace(workspaceId).isNeverContactedAutoErase(), consentClocksRun(workspaceId));
    }

    /** The period alone, with when the workspace chose it: one read, for the standard privacy notice. */
    @Transactional(readOnly = true)
    public CandidateRetentionChoice choiceOf(UUID workspaceId) {
        return jdbc.query("""
                SELECT candidate_retention_months, updated_at FROM app_lm_workspace_retention
                WHERE workspace_id = :workspaceId
                """, new MapSqlParameterSource("workspaceId", workspaceId),
                (row, index) -> new CandidateRetentionChoice(row.getObject("candidate_retention_months", Integer.class),
                        row.getTimestamp("updated_at").toInstant()))
                .stream().findFirst()
                .orElseGet(() -> new CandidateRetentionChoice(settings.candidateMonths(), null));
    }

    /** Off is always allowed; so is on, which only lets the daily pass do what Delete does. A no-op records nothing. */
    @Transactional
    public CandidateRetentionResponse changeNeverContactedAutoErase(UUID actorId, UUID workspaceId, boolean autoErase,
                                                                    HttpServletRequest httpRequest) {
        Workspace workspace = workspaces.lockById(workspaceId)
                .orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
        if (workspace.isNeverContactedAutoErase() != autoErase) {
            workspace.changeNeverContactedAutoErase(autoErase);
            audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                    .actor(actorId).workspace(workspaceId).from(httpRequest)
                    .detail("section", "retention")
                    .detail("dailyDeletion", autoErase ? "on" : "off")
                    .record();
        }
        return period(workspaceId);
    }

    public NeverContactedDueResponse neverContactedDue(UUID workspaceId) {
        NeverContactedDue due = neverContacted.map(rule -> rule.dueIn(workspaceId))
                .orElse(new NeverContactedDue(null, null, 0));
        return new NeverContactedDueResponse(due.months(), due.cutoff(), due.total());
    }

    /** One batch of an admin's Delete of the never-contacted; each person is erased under the admin's name. */
    public NeverContactedEraseResponse eraseNeverContacted(UUID actorId, UUID workspaceId, int limit,
                                                           HttpServletRequest httpRequest) {
        if (neverContacted.isEmpty()) {
            return new NeverContactedEraseResponse(0, 0, 0);
        }
        NeverContactedErasure rule = neverContacted.get();
        NeverContactedErased erased = rule.eraseNow(actorId, workspaceId, limit, httpRequest);
        return new NeverContactedEraseResponse(erased.erased(), erased.sendInFlight(), rule.dueIn(workspaceId).total());
    }

    private Workspace requireWorkspace(UUID workspaceId) {
        return workspaces.findById(workspaceId).orElseThrow(() -> ApiException.of(ErrorCode.WORKSPACE_NOT_FOUND));
    }

    /**
     * In consent mode, with data protection on, each standing keeps its own clock (#1475, E1) and the workspace's period
     * stops applying: no consent is listed six months after the last activity, unless a consent or a recent ask holds
     * them longer. Nobody is deleted on a clock; it only lists them here.
     */
    private boolean consentClocksRun(UUID workspaceId) {
        return dataProtection && privacy.settingsOf(workspaceId).trackConsent();
    }

    /** The months of untouched time that lists a person; null is never. */
    private Integer reviewMonthsOf(UUID workspaceId) {
        // Boxed on purpose: a ternary of an int and an Integer unboxes the Integer, and a chosen "never" is null.
        return consentClocksRun(workspaceId) ? Integer.valueOf(ConsentClocks.NO_CONSENT_MONTHS)
                : period(workspaceId).months();
    }

    /** Recorded only where something changed, as every workspace setting is. */
    @Transactional
    public CandidateRetentionResponse changePeriod(UUID actorId, UUID workspaceId, Integer months,
                                                   HttpServletRequest httpRequest) {
        if (months != null && !RetentionSettings.CANDIDATE_MONTHS.contains(months)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "months",
                    "Choose 12, 24, 36 or 60 months, or never");
        }
        if (chosenPeriodOf(workspaceId).filter(held -> Objects.equals(held.months(), months)).isPresent()) {
            return period(workspaceId);
        }
        jdbc.update("""
                INSERT INTO app_lm_workspace_retention (workspace_id, candidate_retention_months)
                VALUES (:workspaceId, :months)
                ON CONFLICT (workspace_id) DO UPDATE SET candidate_retention_months = EXCLUDED.candidate_retention_months
                """, new MapSqlParameterSource("workspaceId", workspaceId).addValue("months", months));
        audit.event(WorkspaceEventType.WORKSPACE_UPDATED)
                .actor(actorId).workspace(workspaceId).from(httpRequest)
                .detail("section", "retention")
                .detail("months", months == null ? "never" : months.toString())
                .record();
        return period(workspaceId);
    }

    @Transactional(readOnly = true)
    public RetentionDueResponse due(UUID workspaceId, int limit, int offset) {
        Integer months = reviewMonthsOf(workspaceId);
        if (months == null) {
            return new RetentionDueResponse(null, null, 0, List.of());
        }
        Instant cutoff = cutoffOf(months);
        MapSqlParameterSource parameters = dueParameters(workspaceId, cutoff)
                .addValue("limit", limit)
                .addValue("offset", offset)
                .addValue("keptKind", KEPT_KIND);
        Long total = jdbc.queryForObject("SELECT count(*) FROM app_lm_person p " + DUE_WHERE, parameters, Long.class);
        List<RetentionDuePersonResponse> people = jdbc.query("""
                SELECT p.id, p.full_name, p.title, owner.full_name AS owner_name,
                       greatest(last.occurred_at, p.retention_kept_at, p.created_at) AS touched_at,
                       CASE WHEN p.retention_kept_at >= coalesce(last.occurred_at, '-infinity')
                            THEN :keptKind ELSE last.kind END AS touched_by,
                       (SELECT count(*) FROM app_lm_project_candidate c WHERE c.person_id = p.id) AS positions,
                       coalesce((SELECT c.company_name FROM app_lm_project_candidate c
                                 WHERE c.person_id = p.id AND c.company_name <> ''
                                 ORDER BY c.created_at DESC LIMIT 1),
                                p.profile -> 'career' -> 0 ->> 'company') AS employer
                FROM app_lm_person p
                LEFT JOIN LATERAL (
                    SELECT a.kind, a.occurred_at FROM app_lm_person_activity a
                    WHERE a.person_id = p.id ORDER BY a.occurred_at DESC, a.id DESC LIMIT 1) last ON true
                LEFT JOIN app_lm_user owner ON owner.id = p.owner_user_id
                """ + DUE_WHERE + """
                ORDER BY touched_at, p.id
                LIMIT :limit OFFSET :offset
                """, parameters, (row, index) -> new RetentionDuePersonResponse(
                        row.getObject("id", UUID.class), row.getString("full_name"), row.getString("title"),
                        row.getString("employer"), row.getTimestamp("touched_at").toInstant(),
                        row.getString("touched_by"), row.getInt("positions"), row.getString("owner_name")));
        return new RetentionDueResponse(months, cutoff, total == null ? 0 : total, people);
    }

    /**
     * Deliberately not {@code @Transactional}: each person is erased in a transaction of their own
     * ({@link PersonErasureService#eraseUnderRetention}), so one still being emailed waits for the next review rather
     * than keeping everyone else. Whether they are still due is asked again once erasure holds their row.
     */
    public RetentionEraseResponse erase(UUID actorId, UUID workspaceId, List<UUID> personIds,
                                        HttpServletRequest httpRequest) {
        Integer months = reviewMonthsOf(workspaceId);
        if (months == null) {
            return new RetentionEraseResponse(0, personIds.size(), 0);
        }
        Instant cutoff = cutoffOf(months);
        int erased = 0;
        int noLongerDue = 0;
        int sendInFlight = 0;
        for (UUID personId : personIds.stream().distinct().toList()) {
            try {
                if (erasure.eraseUnderRetention(actorId, workspaceId, personId,
                        held -> isDue(workspaceId, held, cutoff), httpRequest)) {
                    erased++;
                } else {
                    noLongerDue++;
                }
            } catch (ApiException refused) {
                if (refused.getCode() != ErrorCode.PERSON_ERASE_SEND_IN_FLIGHT) {
                    throw refused;
                }
                sendInFlight++;
            }
        }
        return new RetentionEraseResponse(erased, noLongerDue, sendInFlight);
    }

    /** Anyone of the workspace ticked, due or not: a keep only ever puts deletion further off. */
    @Transactional
    public RetentionKeepResponse keep(UUID actorId, UUID workspaceId, List<UUID> personIds,
                                      HttpServletRequest httpRequest) {
        List<UUID> kept = jdbc.queryForList("""
                UPDATE app_lm_person SET retention_kept_at = :now, retention_kept_by = :actorId
                WHERE workspace_id = :workspaceId AND id IN (:personIds)
                RETURNING id
                """, new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("now", Timestamp.from(clock.instant()))
                .addValue("actorId", actorId)
                .addValue("personIds", personIds.stream().distinct().toList()), UUID.class);
        kept.forEach(personId -> audit.event(ProjectEventType.PERSON_RETENTION_KEPT)
                .actor(actorId).workspace(workspaceId).target("person", personId).from(httpRequest)
                .record());
        return new RetentionKeepResponse(kept.size());
    }

    private boolean isDue(UUID workspaceId, UUID personId, Instant cutoff) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM app_lm_person p " + DUE_WHERE
                        + " AND p.id = :personId)",
                dueParameters(workspaceId, cutoff).addValue("personId", personId), Boolean.class));
    }

    /** Empty where the workspace has not chosen. */
    private Optional<ChosenPeriod> chosenPeriodOf(UUID workspaceId) {
        return jdbc.query("""
                SELECT candidate_retention_months FROM app_lm_workspace_retention WHERE workspace_id = :workspaceId
                """, new MapSqlParameterSource("workspaceId", workspaceId),
                (row, index) -> new ChosenPeriod(row.getObject("candidate_retention_months", Integer.class)))
                .stream().findFirst();
    }

    private Instant cutoffOf(int months) {
        return clock.instant().atZone(ZoneOffset.UTC).minusMonths(months).toInstant();
    }

    private MapSqlParameterSource dueParameters(UUID workspaceId, Instant cutoff) {
        return new MapSqlParameterSource("workspaceId", workspaceId).addValue("cutoff", Timestamp.from(cutoff))
                .addValue("consentClocks", consentClocksRun(workspaceId))
                .addValue("now", Timestamp.from(clock.instant()))
                .addValue("askedCutoff", Timestamp.from(clock.instant().atZone(ZoneOffset.UTC)
                        .minusMonths(ConsentClocks.ASKED_MONTHS).toInstant()))
                .addValue("consentKinds", CONSENT_KINDS);
    }

    /** A workspace's own choice; null months is never. */
    private record ChosenPeriod(Integer months) {}
}
