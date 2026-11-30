package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import app.lightmove.api.workspace.model.WorkspaceFounded;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A new workspace starts in the jurisdiction its firm's country implies (#1479): a UAE firm is in the UAE from its first
 * minute, before any admin opens Settings. Whether that holds consent mode is the deployment's list, read with the
 * settings; nothing else on the row is chosen for the firm.
 */
@Component
@RequiredArgsConstructor
public class JurisdictionSeeding {

    private static final String UAE_COUNTRY = "united arab emirates";

    private final NamedParameterJdbcTemplate jdbc;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFounded(WorkspaceFounded founded) {
        PrivacyJurisdiction jurisdiction = startingJurisdictionOf(founded.companyCountry());
        if (jurisdiction == null) {
            return;
        }
        jdbc.update("""
                INSERT INTO app_lm_workspace_candidate_privacy (workspace_id, jurisdiction, updated_by)
                VALUES (:workspaceId, :jurisdiction, :founder)
                ON CONFLICT (workspace_id) DO NOTHING
                """, new MapSqlParameterSource("workspaceId", founded.workspaceId())
                .addValue("jurisdiction", jurisdiction.name())
                .addValue("founder", founded.founderUserId()));
    }

    /** The universe spells the country out; V267 matches the same spelling, without regard to case. */
    static PrivacyJurisdiction startingJurisdictionOf(String companyCountry) {
        return companyCountry != null && UAE_COUNTRY.equals(companyCountry.strip().toLowerCase(Locale.ROOT))
                ? PrivacyJurisdiction.UAE : null;
    }
}
