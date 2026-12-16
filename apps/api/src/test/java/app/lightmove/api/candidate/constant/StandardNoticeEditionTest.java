package app.lightmove.api.candidate.constant;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The SPA's {@code hostedNoticeEdition.test.ts} fingerprints the standard notice's words against the last edition in
 * {@code standard-notice-editions.json}; this holds the edition people are recorded under to the same entry, so new
 * words cannot ship under an old edition's name.
 */
class StandardNoticeEditionTest {

    @Test
    @DisplayName("people are recorded under the edition whose words the SPA publishes")
    void theCurrentEditionIsTheLastPublished() throws Exception {
        JsonNode editions;
        try (InputStream file = getClass().getResourceAsStream("/standard-notice-editions.json")) {
            editions = new ObjectMapper().readTree(file);
        }
        JsonNode last = editions.get(editions.size() - 1);

        assertThat(last.get("edition").asText()).isEqualTo(StandardNoticeEdition.CURRENT);
        assertThat(LocalDate.parse(last.get("publishedOn").asText())).isEqualTo(StandardNoticeEdition.PUBLISHED_ON);
    }
}
