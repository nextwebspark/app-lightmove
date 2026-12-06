package app.lightmove.api.core.wording.service;

import app.lightmove.api.core.wording.model.LiveWording;
import app.lightmove.api.core.wording.model.WordingOverride;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Reads the wording release the live label names. A platform table: no workspace. Writes are the console's. */
@Repository
@RequiredArgsConstructor
public class WordingStore {

    private static final TypeReference<Map<String, WordingOverride>> OVERRIDES = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final ObjectMapper json;

    public LiveWording live() {
        return jdbc.sql("""
                        SELECT r.version, r.overrides::text AS overrides
                        FROM app_lm_platform_wording_label l
                        JOIN app_lm_platform_wording_release r ON r.version = l.version
                        WHERE l.label = 'live'
                        """)
                .query((row, index) -> new LiveWording(row.getInt("version"),
                        json.readValue(row.getString("overrides"), OVERRIDES)))
                .optional()
                .orElse(LiveWording.SHIPPED);
    }
}
