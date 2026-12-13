package app.lightmove.api.candidate.service;

import app.lightmove.api.workspace.model.WorkspaceFounded;
import app.lightmove.api.workspace.model.WorkspaceRenamed;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A new workspace starts with its candidate privacy filled in, so its first outreach email already names the firm: the
 * workspace's name as its legal name and the founder as its privacy contact. An admin changes either in Settings; the
 * notice link is never guessed.
 */
@Component
@RequiredArgsConstructor
public class CandidatePrivacySeeding {

    private final NamedParameterJdbcTemplate jdbc;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFounded(WorkspaceFounded founded) {
        jdbc.update("""
                INSERT INTO app_lm_workspace_candidate_privacy
                    (workspace_id, controller_name, privacy_contact_email, updated_by)
                VALUES (:workspaceId, :firmName, :founderEmail, :founder)
                ON CONFLICT (workspace_id) DO NOTHING
                """, new MapSqlParameterSource("workspaceId", founded.workspaceId())
                .addValue("firmName", founded.firmName())
                .addValue("founderEmail", founded.founderEmail())
                .addValue("founder", founded.founderUserId()));
    }

    /** Only a name nobody has changed follows: one an admin typed is theirs. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onRenamed(WorkspaceRenamed renamed) {
        if (Objects.equals(renamed.previousName(), renamed.name())) {
            return;
        }
        jdbc.update("""
                UPDATE app_lm_workspace_candidate_privacy SET controller_name = :name
                WHERE workspace_id = :workspaceId AND controller_name = :previousName
                """, new MapSqlParameterSource("workspaceId", renamed.workspaceId())
                .addValue("name", renamed.name())
                .addValue("previousName", renamed.previousName()));
    }
}
