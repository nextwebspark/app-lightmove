package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.model.ConsentClocks;
import app.lightmove.api.project.model.ProjectArchived;
import app.lightmove.api.project.model.ProjectRestored;
import java.sql.Timestamp;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A consent for a position runs while the position is open and twelve months after it closes (#1475, E1). Archiving
 * the position starts that clock on every consent given for it, in the archiving transaction; restoring it stops the
 * clock again on each one still in force. One the daily scan already expired stays expired.
 */
@Component
@RequiredArgsConstructor
class PositionCloseConsents {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onArchived(ProjectArchived archived) {
        jdbc.update("""
                UPDATE app_lm_person_consent SET valid_until = :until
                WHERE workspace_id = :workspaceId AND project_id = :projectId AND purpose = 'MANDATE'
                  AND status = 'GIVEN' AND valid_until IS NULL
                """, new MapSqlParameterSource("workspaceId", archived.workspaceId())
                .addValue("projectId", archived.projectId())
                .addValue("until", Timestamp.from(ConsentClocks.afterPositionCloses(archived.archivedAt()))));
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onRestored(ProjectRestored restored) {
        jdbc.update("""
                UPDATE app_lm_person_consent SET valid_until = NULL
                WHERE workspace_id = :workspaceId AND project_id = :projectId AND purpose = 'MANDATE'
                  AND status = 'GIVEN' AND valid_until > :now
                """, new MapSqlParameterSource("workspaceId", restored.workspaceId())
                .addValue("projectId", restored.projectId())
                .addValue("now", Timestamp.from(clock.instant())));
    }
}
