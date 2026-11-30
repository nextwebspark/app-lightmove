package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.CandidatePrivacyMode;
import app.lightmove.api.candidate.constant.LawfulBasis;
import app.lightmove.api.candidate.constant.PrivacyJurisdiction;
import app.lightmove.api.workspace.model.WorkspaceFounded;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * A new workspace starts in the jurisdiction its firm's country implies (#1479): a UAE firm is in consent mode with
 * Consent as the default basis from its first minute (B13), before any admin opens Settings.
 */
@Component
@RequiredArgsConstructor
public class JurisdictionSeeding {

    private final JurisdictionPolicy jurisdictions;
    private final NamedParameterJdbcTemplate jdbc;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onFounded(WorkspaceFounded founded) {
        PrivacyJurisdiction jurisdiction = jurisdictions.startingJurisdictionOf(founded.companyCountry());
        if (jurisdiction == null) {
            return;
        }
        boolean consent = jurisdictions.requiresConsent(jurisdiction);
        jdbc.update("""
                INSERT INTO app_lm_workspace_candidate_privacy
                    (workspace_id, jurisdiction, privacy_mode, default_lawful_basis, updated_by)
                VALUES (:workspaceId, :jurisdiction, :mode, :basis, :founder)
                ON CONFLICT (workspace_id) DO NOTHING
                """, new MapSqlParameterSource("workspaceId", founded.workspaceId())
                .addValue("jurisdiction", jurisdiction.name())
                .addValue("mode", (consent ? CandidatePrivacyMode.CONSENT : CandidatePrivacyMode.NOTICES).name())
                .addValue("basis", (consent ? LawfulBasis.CONSENT : LawfulBasis.LEGITIMATE_INTEREST).name())
                .addValue("founder", founded.founderUserId()));
    }
}
