package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PersonActivityKind;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * When anything but a consent line last touched a person, as the candidate retention review counts it
 * ({@code CandidateRetentionService.DUE_WHERE}): their adding, an admin's keep, their latest activity, or their import
 * by a migration (F5). Asking for consent is not a touch, so a request nobody answers keeps nobody. A change here
 * changes that review's rule too.
 */
@Component
@RequiredArgsConstructor
class PersonLastTouch {

    private final NamedParameterJdbcTemplate jdbc;

    Instant of(UUID personId) {
        return jdbc.queryForObject("""
                SELECT greatest(p.created_at, p.retention_kept_at,
                                (SELECT max(a.occurred_at) FROM app_lm_person_activity a
                                 WHERE a.person_id = p.id AND a.kind NOT IN (:consentKinds)),
                                (SELECT max(r.imported_at) FROM app_lm_migration_record r
                                 WHERE r.person_id = p.id AND r.target_entity = 'PERSON'))
                FROM app_lm_person p WHERE p.id = :personId
                """, new MapSqlParameterSource("personId", personId)
                .addValue("consentKinds", PersonActivityKind.consentKinds()),
                (row, index) -> row.getTimestamp(1).toInstant());
    }
}
