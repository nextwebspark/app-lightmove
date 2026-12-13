package app.lightmove.api.candidate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Names a version of a firm's own notice by the day (UTC) its link was saved (#1474, V286), so every telling records
 * which text it pointed to. A name is never used twice: a later save that day is "-2", "-3".
 */
@Component
@RequiredArgsConstructor
class PrivacyNoticeVersionRecorder {

    static final int MOST_VERSIONS_A_DAY = 50;

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    String record(UUID actorId, UUID workspaceId, String noticeUrl) {
        String day = LocalDate.now(clock.withZone(ZoneOffset.UTC)).toString();
        MapSqlParameterSource parameters = new MapSqlParameterSource("workspaceId", workspaceId)
                .addValue("noticeUrl", noticeUrl)
                .addValue("actorId", actorId);
        for (int attempt = 1; attempt <= MOST_VERSIONS_A_DAY; attempt++) {
            String version = attempt == 1 ? day : day + "-" + attempt;
            int added = jdbc.update("""
                    INSERT INTO app_lm_workspace_privacy_notice_version (workspace_id, version, notice_url, published_by)
                    VALUES (:workspaceId, :version, :noticeUrl, :actorId)
                    ON CONFLICT (workspace_id, version) DO NOTHING
                    """, parameters.addValue("version", version));
            if (added > 0) {
                return version;
            }
        }
        throw new IllegalStateException("Every notice version name for " + day + " is taken");
    }
}
