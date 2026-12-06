package app.lightmove.api.core.wording;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.wording.service.WordingCatalogue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class WordingCatalogueTest {

    private final WordingCatalogue catalogue = new WordingCatalogue(JsonMapper.builder().build());

    @Test
    @DisplayName("names the keys it does not hold, and only those")
    void namesTheMissingKeys() {
        assertThat(catalogue.missing(List.of("emails.verification.body", "reports.cover.title", "no.such.text")))
                .containsExactly("no.such.text");
    }

    @Test
    @DisplayName("finds every never-on-screen word a text holds, in the list's order")
    void findsEveryListedWord() {
        assertThat(catalogue.neverOnScreenWordsIn("Nylas, then enrichment")).containsExactly("Nylas", "enrichment");
    }
}
