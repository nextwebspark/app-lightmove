package app.lightmove.api.candidate.service;

import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Who answered a data request and for which firm, as the export and the erasure letter name them. */
@Component
@RequiredArgsConstructor
class DataRequestNames {

    private final NamedParameterJdbcTemplate jdbc;

    String colleagueNameOf(UUID userId) {
        return jdbc.query("SELECT full_name FROM app_lm_user WHERE id = :userId",
                        new MapSqlParameterSource("userId", userId), (row, index) -> row.getString("full_name"))
                .stream().filter(Objects::nonNull).findFirst().orElse("An admin");
    }

    String workspaceNameOf(UUID workspaceId) {
        return jdbc.queryForObject("SELECT name FROM app_lm_workspace WHERE id = :workspaceId",
                new MapSqlParameterSource("workspaceId", workspaceId), String.class);
    }
}
